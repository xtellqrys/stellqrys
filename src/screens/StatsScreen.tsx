import { BarChart3, CalendarDays, Clock3, Gamepad2, Timer, TrendingUp } from 'lucide-react';
import { useProfileStore } from '../stores/appStore';

function formatDuration(seconds: number) {
  const hours = Math.floor(seconds / 3600);
  const minutes = Math.floor((seconds % 3600) / 60);
  if (hours > 0) return `${hours}h ${minutes}m`;
  return `${minutes}m`;
}

function localDateKey(date: Date) {
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`;
}

function buildDailySeries(playHistory: Array<{ date: string; seconds: number }>[]) {
  const daily = new Map<string, number>();
  playHistory.flat().forEach((entry) => {
    daily.set(entry.date, (daily.get(entry.date) || 0) + entry.seconds);
  });

  return Array.from({ length: 14 }, (_, index) => {
    const date = new Date();
    date.setDate(date.getDate() - (13 - index));
    const key = localDateKey(date);
    return {
      key,
      label: date.toLocaleDateString(undefined, { weekday: 'short' }),
      seconds: daily.get(key) || 0,
    };
  });
}

export function StatsScreen() {
  const { profiles } = useProfileStore();
  const playHistory = profiles.map((profile) => profile.playHistory || []);
  const totalPlaytime = profiles.reduce((sum, profile) => sum + (profile.playtimeSeconds || 0), 0);
  const sessions = profiles.reduce((sum, profile) => sum + (profile.sessionCount || 0), 0);
  const activeDays = new Set(playHistory.flat().map((entry) => entry.date)).size;
  const averageSession = sessions > 0 ? totalPlaytime / sessions : 0;
  const dailySeries = buildDailySeries(playHistory);
  const largestDay = Math.max(1, ...dailySeries.map((day) => day.seconds));
  const hourlySessions = Array.from({ length: 24 }, (_, hour) =>
    playHistory.flat().reduce(
      (sum, entry) => sum + (entry.hourlySessions?.[hour] || 0),
      0,
    )
  );
  const largestHour = Math.max(1, ...hourlySessions);

  return (
    <div className="mx-auto w-full max-w-[1480px] space-y-5">
      <div>
        <p className="eyebrow">Performance</p>
        <div className="mt-1 flex flex-wrap items-end justify-between gap-3">
          <div>
            <h1 className="text-3xl font-semibold">Play stats</h1>
            <p className="mt-1 text-caption text-text-muted">
              Local playtime across your versions and profiles. No telemetry leaves this device.
            </p>
          </div>
          <span className="badge badge-primary">
            <TrendingUp className="h-3.5 w-3.5" />
            Last 14 days
          </span>
        </div>
      </div>

      <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
        <StatCard icon={Clock3} label="Total playtime" value={formatDuration(totalPlaytime)} />
        <StatCard icon={Gamepad2} label="Sessions" value={sessions.toString()} />
        <StatCard icon={Timer} label="Average session" value={formatDuration(averageSession)} />
        <StatCard icon={CalendarDays} label="Active days" value={activeDays.toString()} />
      </div>

      <section className="glass-surface rounded-xl p-4 sm:p-5">
        <div className="mb-5 flex items-center justify-between gap-3">
          <div>
            <h2 className="text-title font-semibold">Daily playtime</h2>
            <p className="text-caption text-text-muted">Minutes played per day</p>
          </div>
          <BarChart3 className="h-5 w-5 text-text-subtle" />
        </div>
        <div className="grid h-56 grid-cols-[repeat(14,minmax(0,1fr))] items-end gap-2 border-b border-border px-1">
          {dailySeries.map((day) => (
            <div key={day.key} className="group flex h-full min-w-0 flex-col justify-end">
              <div
                className="relative w-full rounded-t bg-primary/75 transition-[height,opacity] duration-normal group-hover:bg-primary"
                style={{ height: `${Math.max(day.seconds > 0 ? 6 : 1, (day.seconds / largestDay) * 100)}%` }}
                title={`${day.key}: ${formatDuration(day.seconds)}`}
              />
              <span className="mt-2 truncate text-center text-caption text-text-subtle">{day.label}</span>
            </div>
          ))}
        </div>
      </section>

      <div className="grid gap-5 xl:grid-cols-[minmax(0,1fr)_320px]">
        <section className="glass-surface rounded-xl p-4 sm:p-5">
          <div className="mb-5">
            <h2 className="text-title font-semibold">When you play</h2>
            <p className="text-caption text-text-muted">Session starts by local hour</p>
          </div>
          <div className="flex h-44 items-end gap-1.5">
            {hourlySessions.map((count, hour) => (
              <div
                key={hour}
                className="flex h-full min-w-0 flex-1 items-end"
                title={`${hour.toString().padStart(2, '0')}:00 · ${count} session${count === 1 ? '' : 's'}`}
              >
                <div
                  className="w-full rounded-t bg-accent/70"
                  style={{ height: `${Math.max(count > 0 ? 5 : 1, (count / largestHour) * 100)}%` }}
                />
              </div>
            ))}
          </div>
          <div className="mt-2 flex justify-between text-caption text-text-subtle">
            <span>00:00</span>
            <span>06:00</span>
            <span>12:00</span>
            <span>18:00</span>
            <span>24:00</span>
          </div>
        </section>

        <section className="glass-surface rounded-xl p-4 sm:p-5">
          <h2 className="text-title font-semibold">Versions</h2>
          <div className="mt-4 space-y-3">
            {profiles.length > 0 ? profiles
              .slice()
              .sort((a, b) => (b.playtimeSeconds || 0) - (a.playtimeSeconds || 0))
              .slice(0, 6)
              .map((profile) => (
                <div key={profile.id} className="rounded-md border border-border bg-surface/40 p-3">
                  <div className="flex items-center justify-between gap-2">
                    <span className="truncate text-small font-medium">{profile.name}</span>
                    <span className="shrink-0 text-caption text-text-muted">
                      {formatDuration(profile.playtimeSeconds || 0)}
                    </span>
                  </div>
                  <p className="mt-1 truncate text-caption text-text-subtle">
                    Fabric · {profile.versionId.replace(/^fabric-loader-[^-]+-/, '')}
                  </p>
                </div>
              )) : (
                <p className="rounded-md border border-dashed border-border p-4 text-center text-caption text-text-muted">
                  Play a profile to start collecting local stats.
                </p>
              )}
          </div>
        </section>
      </div>
    </div>
  );
}

function StatCard({
  icon: Icon,
  label,
  value,
}: {
  icon: typeof Clock3;
  label: string;
  value: string;
}) {
  return (
    <div className="glass-surface flex items-center gap-3 rounded-xl p-4">
      <span className="grid h-10 w-10 shrink-0 place-items-center rounded-md bg-primary/10 text-primary">
        <Icon className="h-5 w-5" />
      </span>
      <div className="min-w-0">
        <p className="text-caption text-text-muted">{label}</p>
        <p className="truncate text-xl font-semibold">{value}</p>
      </div>
    </div>
  );
}
