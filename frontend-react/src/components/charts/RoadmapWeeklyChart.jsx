import {
  Bar,
  BarChart,
  CartesianGrid,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';

export function RoadmapWeeklyChart({ data }) {
  return (
    <div style={{ width: '100%', minWidth: 0, height: 225 }} data-testid="roadmap-weekly-chart">
      <ResponsiveContainer width="100%" height={215} minWidth={0} initialDimension={{ width: 480, height: 215 }}>
        <BarChart data={data} margin={{ top: 8, right: 8, left: -20, bottom: 0 }}>
          <CartesianGrid strokeDasharray="3 3" stroke="var(--border-subtle)" vertical={false} />
          <XAxis dataKey="label" tick={{ fill: 'var(--text-secondary)', fontSize: 12 }} />
          <YAxis allowDecimals={false} tick={{ fill: 'var(--text-secondary)', fontSize: 12 }} />
          <Tooltip
            contentStyle={{
              backgroundColor: 'var(--bg-elevated)',
              border: '1px solid var(--border-strong)',
              borderRadius: '12px',
              color: 'var(--text-primary)',
            }}
          />
          <Bar dataKey="completed" stackId="p" fill="#D86D4E" name="Completed" />
          <Bar dataKey="pending" stackId="p" fill="#B692C8" radius={[6, 6, 0, 0]} name="Pending" />
        </BarChart>
      </ResponsiveContainer>
    </div>
  );
}

export default RoadmapWeeklyChart;
