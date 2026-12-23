import {
  Bar,
  BarChart,
  CartesianGrid,
  Cell,
  Pie,
  PieChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { Card } from '../ui/Card';

const TOOLTIP_STYLE = {
  backgroundColor: 'var(--bg-elevated)',
  border: '1px solid var(--border-strong)',
  borderRadius: '12px',
  color: 'var(--text-primary)',
  fontSize: '0.84rem',
};

export function ApplicationsAnalyticsCharts({ statusChartData, workModeChartData }) {
  return (
    <section className="cp-apps__analytics-grid" aria-label="Application analytics">
      <Card variant="elevated">
        <h2 style={{ fontSize: '1.12rem', marginBottom: '0.3rem' }}>Applications by Stage</h2>
        <p style={{ fontSize: '0.85rem', marginBottom: '1rem' }}>
          Live counts from your tracked job pipeline.
        </p>
        <div style={{ width: '100%', minWidth: 0, height: 265 }} data-testid="apps-status-chart">
          <ResponsiveContainer width="100%" height={255} minWidth={0} initialDimension={{ width: 480, height: 255 }}>
            <BarChart data={statusChartData} margin={{ top: 10, right: 10, left: -20, bottom: 28 }}>
              <CartesianGrid strokeDasharray="3 3" stroke="var(--border-subtle)" vertical={false} />
              <XAxis
                dataKey="name"
                tick={{ fill: 'var(--text-secondary)', fontSize: 11 }}
                interval={0}
                angle={-22}
                textAnchor="end"
                height={52}
              />
              <YAxis allowDecimals={false} tick={{ fill: 'var(--text-secondary)', fontSize: 12 }} />
              <Tooltip contentStyle={TOOLTIP_STYLE} />
              <Bar dataKey="count" radius={[6, 6, 0, 0]}>
                {statusChartData.map((entry) => (
                  <Cell key={entry.name} fill={entry.color} />
                ))}
              </Bar>
            </BarChart>
          </ResponsiveContainer>
        </div>
      </Card>

      <Card variant="elevated">
        <h2 style={{ fontSize: '1.12rem', marginBottom: '0.3rem' }}>Work Mode Distribution</h2>
        <p style={{ fontSize: '0.85rem', marginBottom: '1rem' }}>
          Breakdown across Remote, Hybrid, and On-site opportunities.
        </p>
        {workModeChartData.length > 0 ? (
          <div style={{ width: '100%', minWidth: 0, height: 260 }} data-testid="apps-workmode-chart">
            <ResponsiveContainer width="100%" height={250} minWidth={0} initialDimension={{ width: 320, height: 250 }}>
              <PieChart>
                <Pie
                  data={workModeChartData}
                  dataKey="count"
                  nameKey="name"
                  innerRadius={56}
                  outerRadius={88}
                  paddingAngle={3}
                >
                  {workModeChartData.map((entry) => (
                    <Cell key={entry.name} fill={entry.color} />
                  ))}
                </Pie>
                <Tooltip contentStyle={TOOLTIP_STYLE} />
              </PieChart>
            </ResponsiveContainer>
          </div>
        ) : (
          <p>No work mode data available yet.</p>
        )}
      </Card>
    </section>
  );
}

export default ApplicationsAnalyticsCharts;
