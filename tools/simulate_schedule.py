# -*- coding: utf-8 -*-
"""模拟 Scheduler 的触发时刻计算，核对任意间隔下的表现。"""
import datetime as dt


def midnight(now):
    d = now.replace(hour=0, minute=0, second=0, microsecond=0)
    return d


def next_multiple_from_midnight(now, step_min):
    step_ms = step_min * 60000
    day_start = midnight(now)
    delta = int((now - day_start).total_seconds() * 1000)
    k = delta // step_ms + 1
    nxt = day_start + dt.timedelta(milliseconds=k * step_ms)
    if nxt <= now:
        nxt += dt.timedelta(minutes=step_min)
    return nxt


def next_trigger(now, anchor, step_min):
    """anchor <= 0 表示首次对齐。"""
    if anchor is None or anchor <= dt.datetime(1970, 1, 1):
        anchor = next_multiple_from_midnight(now, step_min)
    nxt = anchor
    while nxt <= now:
        nxt += dt.timedelta(minutes=step_min)
    return nxt, anchor


def run(start, interval, count=6, anchor=None):
    now = start
    times = []
    for _ in range(count):
        t, anchor = next_trigger(now, anchor, interval)
        times.append(t.strftime('%H:%M'))
        now = t + dt.timedelta(seconds=1)   # 闹钟在整点触发
    return times


start = dt.datetime(2026, 12, 12, 22, 57, 0)
print('现在 22:57，各间隔下的前几次报时：')
for n in (1, 5, 15, 23, 30, 45, 60, 90, 120, 720):
    print('  每 %4d 分钟 -> %s' % (n, '  '.join(run(start, n, 5))))

print()
print('不同起始时间下，30 分钟间隔是否仍然落在 :00/:30：')
for hhmm in ('08:03', '13:37', '21:58', '23:59'):
    t = dt.datetime.strptime('2026-12-12 ' + hhmm, '%Y-%m-%d %H:%M')
    print('  %s -> %s' % (hhmm, '  '.join(run(t, 30, 4))))
