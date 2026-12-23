package com.careerpilot.jobfinder.source;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;

/**
 * Executes multi-board/company ATS requests with bounded concurrency, per-key timeout isolation
 * (started only once a worker begins executing the key), and an overall batch deadline so hung
 * or slow employer boards cannot starve healthy sibling boards or block requests indefinitely.
 */
public final class ConcurrentSourceHelper {

    private ConcurrentSourceHelper() {
    }

    public record KeyOutcome(
            String key,
            boolean succeeded,
            boolean timedOut,
            List<NormalizedListingDraft> drafts,
            String error
    ) {}

    public record BatchResult(
            List<NormalizedListingDraft> listings,
            int succeededCount,
            int failedCount,
            int timedOutCount,
            List<String> succeededKeys,
            List<String> failedKeys,
            List<String> timedOutKeys,
            long latencyMs,
            String diagnosticSummary
    ) {
        public BatchResult(
                List<NormalizedListingDraft> listings,
                int succeededCount,
                int failedCount,
                long latencyMs,
                String diagnosticSummary) {
            this(listings, succeededCount, failedCount, 0, List.of(), List.of(), List.of(), latencyMs, diagnosticSummary);
        }
    }

    public static BatchResult executeBatch(
            List<String> rawKeys,
            int maxConcurrency,
            long perKeyTimeoutMs,
            Function<String, List<NormalizedListingDraft>> loader) {
        long effectiveTimeout = Math.max(2_000L, perKeyTimeoutMs);
        long defaultBatchDeadlineMs = Math.max(effectiveTimeout, Math.min(60_000L, effectiveTimeout * 2L));
        return executeBatch(rawKeys, maxConcurrency, effectiveTimeout, defaultBatchDeadlineMs, loader);
    }

    public static BatchResult executeBatch(
            List<String> rawKeys,
            int maxConcurrency,
            long perKeyTimeoutMs,
            long overallBatchTimeoutMs,
            Function<String, List<NormalizedListingDraft>> loader) {
        long startNs = System.nanoTime();
        List<String> keys = rawKeys == null ? List.of() : rawKeys.stream()
                .filter(k -> k != null && !k.isBlank())
                .map(String::trim)
                .distinct()
                .toList();

        if (keys.isEmpty()) {
            return new BatchResult(List.of(), 0, 0, 0, List.of(), List.of(), List.of(), 0L, null);
        }

        int poolSize = Math.min(Math.max(1, maxConcurrency), keys.size());
        long effectiveTimeout = Math.max(2_000L, perKeyTimeoutMs);
        long effectiveBatchTimeout = Math.max(effectiveTimeout, overallBatchTimeoutMs);
        long deadlineNs = startNs + TimeUnit.MILLISECONDS.toNanos(effectiveBatchTimeout);
        List<KeyOutcome> outcomes;

        if (poolSize == 1) {
            outcomes = new ArrayList<>(keys.size());
            for (String key : keys) {
                if (System.nanoTime() >= deadlineNs || Thread.currentThread().isInterrupted()) {
                    outcomes.add(new KeyOutcome(key, false, true, List.of(), "Timed out (batch deadline reached)"));
                    continue;
                }
                outcomes.add(runSafely(key, loader));
            }
        } else {
            java.util.concurrent.ThreadFactory workerFactory = r -> {
                Thread t = new Thread(r, "careerpilot-board-worker");
                t.setDaemon(true);
                return t;
            };
            java.util.concurrent.ThreadFactory timerFactory = r -> {
                Thread t = new Thread(r, "careerpilot-board-timer");
                t.setDaemon(true);
                return t;
            };
            ExecutorService workerPool = Executors.newFixedThreadPool(poolSize, workerFactory);
            ScheduledExecutorService timerPool = Executors.newSingleThreadScheduledExecutor(timerFactory);
            List<CompletableFuture<KeyOutcome>> slotFutures = new ArrayList<>(keys.size());
            List<Future<?>> workerFutures = new ArrayList<>(keys.size());
            try {
                for (String key : keys) {
                    CompletableFuture<KeyOutcome> slotFuture = new CompletableFuture<>();
                    slotFutures.add(slotFuture);
                    Future<?> workerFuture = workerPool.submit(() -> {
                        if (slotFuture.isDone() || System.nanoTime() >= deadlineNs || Thread.currentThread().isInterrupted()) {
                            slotFuture.complete(new KeyOutcome(key, false, true, List.of(), "Timed out (batch deadline reached)"));
                            return;
                        }
                        Thread workerThread = Thread.currentThread();
                        AtomicBoolean finished = new AtomicBoolean(false);
                        ScheduledFuture<?> timeoutTask = timerPool.schedule(() -> {
                            synchronized (finished) {
                                if (!finished.get() && slotFuture.complete(
                                        new KeyOutcome(key, false, true, List.of(), "Timed out after " + effectiveTimeout + "ms"))) {
                                    workerThread.interrupt();
                                }
                            }
                        }, effectiveTimeout, TimeUnit.MILLISECONDS);
                        try {
                            slotFuture.complete(runSafely(key, loader));
                        } finally {
                            synchronized (finished) {
                                finished.set(true);
                            }
                            timeoutTask.cancel(false);
                        }
                    });
                    workerFutures.add(workerFuture);
                }

                long remainingMs = Math.max(0L, TimeUnit.NANOSECONDS.toMillis(deadlineNs - System.nanoTime()));
                try {
                    CompletableFuture.allOf(slotFutures.toArray(new CompletableFuture[0]))
                            .get(remainingMs, TimeUnit.MILLISECONDS);
                } catch (TimeoutException te) {
                    // Mark unfinished tasks timed out below while preserving completed boards
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                } catch (Exception ignored) {
                    // Individual outcomes handle errors cleanly
                }

                outcomes = new ArrayList<>(keys.size());
                for (int i = 0; i < keys.size(); i++) {
                    CompletableFuture<KeyOutcome> slot = slotFutures.get(i);
                    if (!slot.isDone()) {
                        slot.complete(new KeyOutcome(keys.get(i), false, true, List.of(), "Timed out (batch deadline reached)"));
                        workerFutures.get(i).cancel(true);
                    }
                    outcomes.add(slot.getNow(new KeyOutcome(keys.get(i), false, true, List.of(), "Timed out (batch deadline reached)")));
                }
            } finally {
                timerPool.shutdownNow();
                workerPool.shutdownNow();
            }
        }

        List<NormalizedListingDraft> combined = new ArrayList<>();
        List<String> succeededKeys = new ArrayList<>();
        List<String> failedKeys = new ArrayList<>();
        List<String> timedOutKeys = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        for (KeyOutcome outcome : outcomes) {
            if (outcome.succeeded()) {
                succeededKeys.add(outcome.key());
                if (outcome.drafts() != null) {
                    combined.addAll(outcome.drafts());
                }
            } else if (outcome.timedOut()) {
                timedOutKeys.add(outcome.key());
                errors.add(outcome.key() + ": " + outcome.error());
            } else {
                failedKeys.add(outcome.key());
                errors.add(outcome.key() + ": " + outcome.error());
            }
        }

        long latencyMs = Math.max(0L, (System.nanoTime() - startNs) / 1_000_000L);
        String summary = errors.isEmpty() ? null : String.join("; ", errors.stream().limit(5).toList());
        return new BatchResult(
                combined,
                succeededKeys.size(),
                failedKeys.size(),
                timedOutKeys.size(),
                List.copyOf(succeededKeys),
                List.copyOf(failedKeys),
                List.copyOf(timedOutKeys),
                latencyMs,
                summary
        );
    }

    private static KeyOutcome runSafely(String key, Function<String, List<NormalizedListingDraft>> loader) {
        try {
            List<NormalizedListingDraft> drafts = loader.apply(key);
            return new KeyOutcome(key, true, false, drafts != null ? drafts : List.of(), null);
        } catch (Exception ex) {
            return new KeyOutcome(key, false, looksLikeTimeout(ex), List.of(), conciseError(ex));
        }
    }

    public static boolean looksLikeTimeout(Throwable ex) {
        Throwable cur = ex;
        while (cur != null) {
            if (cur instanceof java.net.SocketTimeoutException || cur instanceof TimeoutException) {
                return true;
            }
            String msg = cur.getMessage();
            if (msg != null) {
                String lower = msg.toLowerCase(java.util.Locale.ROOT);
                if (lower.contains("timed out") || lower.contains("timeout")) {
                    return true;
                }
            }
            cur = cur.getCause();
        }
        return false;
    }

    static String conciseError(Throwable ex) {
        Throwable root = ex instanceof CompletionException && ex.getCause() != null ? ex.getCause() : ex;
        String msg = root.getMessage();
        if (msg == null || msg.isBlank()) {
            return root.getClass().getSimpleName();
        }
        return msg.length() <= 100 ? msg : msg.substring(0, 100) + "...";
    }
}
