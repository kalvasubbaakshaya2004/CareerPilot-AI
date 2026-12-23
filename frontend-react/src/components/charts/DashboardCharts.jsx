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

const CHART_TOOLTIP_STYLE = {
  backgroundColor: 'var(--bg-elevated)',
  border: '1px solid var(--border-strong)',
  borderRadius: '12px',
  color: 'var(--text-primary)',
  fontSize: '0.84rem',
  boxShadow: 'var(--shadow-sm)',
};

export function WeeklyPlannerChart({ data }) {
  return (
    <div className="cp-dash__chart-wrap" data-testid="weekly-planner-chart">
      <ResponsiveContainer width="100%" height={240} minWidth={0} initialDimension={{ width: 480, height: 240 }}>
        <BarChart data={data} margin={{ top: 8, right: 8, left: -18, bottom: 0 }}>
          <CartesianGrid strokeDasharray="3 3" stroke="var(--border-subtle)" vertical={false} />
          <XAxis dataKey="label" tick={{ fill: 'var(--text-secondary)', fontSize: 12 }} />
          <YAxis allowDecimals={false} tick={{ fill: 'var(--text-secondary)', fontSize: 12 }} />
          <Tooltip
            contentStyle={CHART_TOOLTIP_STYLE}
            formatter={(value, name) => [
              `${value} task${value === 1 ? '' : 's'}`,
              name === 'completed' ? 'Completed' : 'Pending',
            ]}
          />
          <Bar dataKey="completed" stackId="tasks" fill="#D86D4E" radius={[0, 0, 4, 4]} name="completed" />
          <Bar dataKey="pending" stackId="tasks" fill="#B692C8" radius={[6, 6, 0, 0]} name="pending" />
        </BarChart>
      </ResponsiveContainer>
    </div>
  );
}

export function PipelineDonutChart({ data }) {
  return (
    <div style={{ width: '100%', minWidth: 0, height: 220 }}>
      <ResponsiveContainer width="100%" height={220} minWidth={0} initialDimension={{ width: 220, height: 220 }}>
        <PieChart>
          <Pie
            data={data}
            dataKey="count"
            nameKey="name"
            innerRadius={52}
            outerRadius={82}
            paddingAngle={3}
          >
            {data.map((entry) => (
              <Cell key={entry.status} fill={entry.color} />
            ))}
          </Pie>
          <Tooltip contentStyle={CHART_TOOLTIP_STYLE} />
        </PieChart>
      </ResponsiveContainer>
    </div>
  );
}

export default WeeklyPlannerChart;
