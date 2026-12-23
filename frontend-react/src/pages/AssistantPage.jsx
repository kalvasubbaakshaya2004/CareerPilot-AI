import { Fragment, useEffect, useRef, useState } from 'react';
import { Bot, Send, Sparkles, Trash2 } from 'lucide-react';
import { Button } from '../components/ui/Button';
import { Badge, Card } from '../components/ui/Card';
import { PageTransition } from '../components/ui/MotionPrimitives';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { apiClient } from '../services/apiClient';
import './ModulePages.css';

function renderInlineFormatting(text, keyPrefix) {
  const parts = String(text || '').split(/(`[^`]+`)/g);
  return parts.map((part, idx) => {
    if (part.startsWith('`') && part.endsWith('`') && part.length >= 2) {
      return (
        <code key={`${keyPrefix}-c-${idx}`} className="cp-chat__inline-code">
          {part.slice(1, -1)}
        </code>
      );
    }
    return <Fragment key={`${keyPrefix}-t-${idx}`}>{part}</Fragment>;
  });
}

function renderMessageContent(content) {
  const raw = String(content || '');
  const segments = raw.split(/(```[\s\S]*?```)/g);
  return segments.map((seg, idx) => {
    if (seg.startsWith('```') && seg.endsWith('```') && seg.length >= 6) {
      const inner = seg.slice(3, -3).replace(/^[a-zA-Z0-9_+-]*\n/, '');
      return (
        <pre key={`code-${idx}`} className="cp-chat__code">
          <code>{inner}</code>
        </pre>
      );
    }
    return <span key={`txt-${idx}`}>{renderInlineFormatting(seg, `seg-${idx}`)}</span>;
  });
}

const STARTER_PROMPTS = [
  'Analyze my skill gaps for my target role and suggest this week’s focus.',
  'How can I improve my ATS resume readiness and interview conversion rate?',
  'Create a 5-day interview preparation checklist based on my current pipeline.',
  'What projects or skills should I highlight as a fresher / early-career applicant?',
];

const FOCUS_OPTIONS = [
  { value: 'GENERAL', label: 'General Career Strategy' },
  { value: 'RESUME_ATS', label: 'Resume & ATS Tailoring' },
  { value: 'INTERVIEW_PREP', label: 'Interview Preparation' },
  { value: 'SKILL_ROADMAP', label: 'Skill Gaps & Roadmap' },
];

export function AssistantPage() {
  const { user, profile } = useAuth();
  const toast = useToast();

  const [focusArea, setFocusArea] = useState('GENERAL');
  const [input, setInput] = useState('');
  const [messages, setMessages] = useState([]);
  const [sending, setSending] = useState(false);
  const [error, setError] = useState('');
  const messagesEndRef = useRef(null);

  useEffect(() => {
    if (messages.length > 0) {
      messagesEndRef.current?.scrollIntoView?.({ behavior: 'smooth', block: 'end' });
    }
  }, [messages.length, sending]);

  const sendMessage = async (rawText) => {
    const text = rawText.trim();
    if (!text) {
      setError('Enter a question for the AI Career Assistant.');
      return;
    }

    setError('');
    const userMsg = {
      id: `u-${Date.now()}`,
      role: 'user',
      content: text,
    };
    const nextMessages = [...messages, userMsg];
    setMessages(nextMessages);
    setInput('');
    setSending(true);

    try {
      const historyPayload = messages.slice(-8).map((m) => ({
        role: m.role,
        content: m.content,
      }));
      const res = await apiClient.chatAssistant({
        message: text,
        focusArea,
        history: historyPayload,
      });
      setMessages((prev) => [
        ...prev,
        {
          id: `a-${Date.now()}`,
          role: 'assistant',
          content: res.reply,
          suggestedActions: res.suggestedActions || [],
          provider: res.provider,
          model: res.model,
          contextUsed: res.contextUsed || [],
        },
      ]);
    } catch (err) {
      const msg = err?.message || 'AI Assistant could not respond right now.';
      setError(msg);
      toast.error('Assistant unavailable', msg);
    } finally {
      setSending(false);
    }
  };

  const handleSubmit = (e) => {
    e.preventDefault();
    sendMessage(input);
  };

  return (
    <PageTransition>
      <div className="cp-mod">
        <Card variant="lavender">
          <div className="cp-mod__hero">
            <div>
              <Badge tone="lavender">AI Career Advisor</Badge>
              <h1 className="cp-mod__title">AI Assistant</h1>
              <p style={{ marginTop: '0.35rem', maxWidth: '64ch' }}>
                Ask questions grounded in your actual CareerPilot profile, saved resumes, tracked skills, and applications.
              </p>
            </div>
            {messages.length > 0 && (
              <Button variant="secondary" size="sm" onClick={() => setMessages([])}>
                <Trash2 size={14} />
                Clear Chat
              </Button>
            )}
          </div>
        </Card>

        <div className="cp-mod__split">
          <div className="cp-mod__stack">
            <Card variant="elevated">
              <h2 style={{ fontSize: '1.05rem', marginBottom: '0.65rem' }}>Conversation Context</h2>
              <div className="cp-field" style={{ marginBottom: '0.85rem' }}>
                <label htmlFor="assistant-focus-select" className="cp-field__label">
                  Advisory Focus
                </label>
                <select
                  id="assistant-focus-select"
                  className="cp-mod__select"
                  value={focusArea}
                  onChange={(e) => setFocusArea(e.target.value)}
                >
                  {FOCUS_OPTIONS.map((opt) => (
                    <option key={opt.value} value={opt.value}>
                      {opt.label}
                    </option>
                  ))}
                </select>
              </div>
              <div className="cp-mod__subpanel" style={{ fontSize: '0.84rem' }}>
                <div style={{ fontWeight: 700, marginBottom: '0.3rem' }}>Grounded Account Data</div>
                <p>
                  Signed in as <strong>{user?.fullName || 'Member'}</strong>
                  {profile?.targetRoles?.length ? ` · Target: ${profile.targetRoles.join(', ')}` : ''}
                </p>
                <p style={{ marginTop: '0.35rem', color: 'var(--text-muted)' }}>
                  Your profile, skills, resumes, and application statuses are read securely on the backend per request.
                </p>
              </div>
            </Card>

            <Card variant="elevated">
              <h2 style={{ fontSize: '1.05rem', marginBottom: '0.65rem' }}>Starter Prompts</h2>
              <div className="cp-mod__list">
                {STARTER_PROMPTS.map((prompt) => (
                  <button
                    key={prompt}
                    type="button"
                    className="cp-mod__item-btn"
                    disabled={sending}
                    onClick={() => sendMessage(prompt)}
                  >
                    <span style={{ fontSize: '0.85rem', fontWeight: 600 }}>{prompt}</span>
                    <Sparkles size={14} color="var(--cp-terracotta)" style={{ flexShrink: 0 }} />
                  </button>
                ))}
              </div>
            </Card>
          </div>

          <Card variant="elevated" style={{ display: 'flex', flexDirection: 'column', gap: '1rem' }}>
            <div className="cp-chat__messages" aria-live="polite">
              {messages.length === 0 ? (
                <div className="cp-mod__subpanel" style={{ textAlign: 'center', padding: '2rem 1.25rem' }}>
                  <Bot size={32} color="var(--cp-terracotta)" style={{ marginBottom: 8 }} aria-hidden="true" />
                  <h2 style={{ fontSize: '1.12rem', marginBottom: '0.35rem' }}>
                    Ready to strategize your next move
                  </h2>
                  <p style={{ fontSize: '0.88rem', maxWidth: '46ch', margin: '0 auto' }}>
                    Pick a starter prompt or ask a question below about your skills, resumes, interviews, or target roles.
                  </p>
                </div>
              ) : (
                messages.map((msg) => (
                  <div
                    key={msg.id}
                    className={`cp-chat__bubble ${
                      msg.role === 'user' ? 'cp-chat__bubble--user' : 'cp-chat__bubble--assistant'
                    }`}
                  >
                    <div>{renderMessageContent(msg.content)}</div>
                    {msg.role === 'assistant' && msg.suggestedActions?.length > 0 && (
                      <div style={{ marginTop: '0.65rem', paddingTop: '0.55rem', borderTop: '1px solid var(--border-subtle)' }}>
                        <strong style={{ fontSize: '0.8rem' }}>Suggested Next Actions:</strong>
                        <ul style={{ margin: '0.3rem 0 0', paddingLeft: '1.1rem', fontSize: '0.83rem' }}>
                          {msg.suggestedActions.map((act, idx) => (
                            <li key={idx}>{act}</li>
                          ))}
                        </ul>
                      </div>
                    )}
                    {msg.role === 'assistant' && msg.contextUsed?.length > 0 && (
                      <div className="cp-mod__chips" style={{ marginTop: '0.55rem' }}>
                        {msg.contextUsed.map((tag) => (
                          <Badge key={tag} tone="peach">
                            {tag}
                          </Badge>
                        ))}
                        {msg.provider && (
                          <Badge tone="lavender">
                            {msg.provider}
                            {msg.model ? ` (${msg.model})` : ''}
                          </Badge>
                        )}
                      </div>
                    )}
                  </div>
                ))
              )}
              <div ref={messagesEndRef} />
            </div>

            {error && (
              <div role="alert" style={{ fontSize: '0.84rem', color: 'var(--status-danger-text)' }}>
                {error}
              </div>
            )}

            <form onSubmit={handleSubmit} className="cp-chat__composer">
              <div className="cp-chat__composer-input">
                <label htmlFor="assistant-message-input" className="sr-only">
                  Ask CareerPilot AI Assistant
                </label>
                <textarea
                  id="assistant-message-input"
                  className="cp-mod__textarea"
                  style={{ minHeight: 62 }}
                  value={input}
                  onChange={(e) => setInput(e.target.value)}
                  onKeyDown={(e) => {
                    if ((e.ctrlKey || e.metaKey) && e.key === 'Enter' && !sending) {
                      e.preventDefault();
                      sendMessage(input);
                    }
                  }}
                  placeholder="Ask about resume improvements, interview prep, or skill gaps..."
                />
              </div>
              <Button type="submit" variant="primary" loading={sending}>
                <Send size={15} />
                Send
              </Button>
            </form>
          </Card>
        </div>
      </div>
    </PageTransition>
  );
}
