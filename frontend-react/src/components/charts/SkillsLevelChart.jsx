import {
  Bar,
  BarChart,
  CartesianGrid,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';

export function SkillsLevelChart({ data }) {
  return (
    <div style={{ width: '100%', minWidth: 0, height: 245 }} data-testid="skills-level-chart">
      <ResponsiveContainer width="100%" height={235} minWidth={0} initialDimension={{ width: 520, height: 235 }}>
        <BarChart data={data} margin={{ top: 8, right: 10, left: -20, bottom: 8 }}>
          <CartesianGrid strokeDasharray="3 3" stroke="var(--border-subtle)" vertical={false} />
          <XAxis dataKey="name" tick={{ fill: 'var(--text-secondary)', fontSize: 11 }} interval={0} />
          <YAxis domain={[0, 5]} allowDecimals={false} tick={{ fill: 'var(--text-secondary)', fontSize: 12 }} />
          <Tooltip
            contentStyle={{
              backgroundColor: 'var(--bg-elevated)',
              border: '1px solid var(--border-strong)',
              borderRadius: '12px',
              color: 'var(--text-primary)',
            }}
          />
          <Bar dataKey="current" fill="#5F8D68" radius={[6, 6, 0, 0]} name="Current Level" />
          <Bar dataKey="target" fill="#D86D4E" radius={[6, 6, 0, 0]} name="Target Level" />
        </BarChart>
      </ResponsiveContainer>
    </div>
  );
}

export default SkillsLevelChart;
