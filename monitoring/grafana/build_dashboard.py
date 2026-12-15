"""Builds the Grafana dashboard (dashboard as code).

    python monitoring/grafana/build_dashboard.py monitoring/grafana/dashboards/java-cicd-node-and-services.json

Edit panels here, not in the JSON. Then reload Grafana: docker compose restart grafana
(on Docker Desktop, file changes from Windows don't reach Grafana's file watcher).
"""
import json
import sys

DS = {"type": "prometheus", "uid": "prometheus"}
NODE = 'job="node"'
# The disk that holds Docker's data: "/" on a normal Linux host, a separate mount on Docker Desktop
DATA_DISK = 'mountpoint=~"/|/mnt/docker-desktop-disk"'
CORES = f'count(count by (cpu) (node_cpu_seconds_total{{{NODE}}}))'

panels = []
pid = 0


def nid():
    global pid
    pid += 1
    return pid


def target(expr, legend="", ref="A", instant=False):
    t = {"datasource": DS, "expr": expr, "legendFormat": legend, "refId": ref, "range": not instant}
    if instant:
        t["instant"] = True
    return t


def row(title, y):
    panels.append({"type": "row", "title": title, "id": nid(), "collapsed": False,
                   "gridPos": {"h": 1, "w": 24, "x": 0, "y": y}, "panels": []})


def stat(title, expr, unit, x, y, w=4, thresholds=None, decimals=None, desc="", mappings=None, color_mode="value"):
    steps = thresholds or [{"color": "green", "value": None}]
    p = {
        "type": "stat", "title": title, "description": desc, "id": nid(), "datasource": DS,
        "gridPos": {"h": 4, "w": w, "x": x, "y": y},
        "targets": [target(expr, instant=True)],
        "fieldConfig": {"defaults": {"unit": unit, "thresholds": {"mode": "absolute", "steps": steps},
                                     "mappings": mappings or [], "color": {"mode": "thresholds"}},
                        "overrides": []},
        "options": {"reduceOptions": {"calcs": ["lastNotNull"], "fields": "", "values": False},
                    "colorMode": color_mode, "graphMode": "none", "textMode": "value", "justifyMode": "center"},
    }
    if decimals is not None:
        p["fieldConfig"]["defaults"]["decimals"] = decimals
    panels.append(p)


def timeseries(title, targets, unit, x, y, w=12, h=8, desc="", stack=False, maxv=None, overrides=None,
               fill=10, legend_calcs=("mean", "max", "lastNotNull")):
    defaults = {
        "unit": unit, "min": 0,
        "custom": {"drawStyle": "line", "lineWidth": 1, "fillOpacity": fill, "showPoints": "never",
                   "spanNulls": True, "stacking": {"mode": "normal" if stack else "none", "group": "A"}},
        "color": {"mode": "palette-classic"},
    }
    if maxv is not None:
        defaults["max"] = maxv
    panels.append({
        "type": "timeseries", "title": title, "description": desc, "id": nid(), "datasource": DS,
        "gridPos": {"h": h, "w": w, "x": x, "y": y},
        "targets": targets,
        "fieldConfig": {"defaults": defaults, "overrides": overrides or []},
        "options": {"legend": {"displayMode": "table", "placement": "bottom", "calcs": list(legend_calcs)},
                    "tooltip": {"mode": "multi", "sort": "desc"}},
    })


pct_steps = [{"color": "green", "value": None}, {"color": "#EAB839", "value": 70}, {"color": "red", "value": 85}]

# ---- Overview
row("Overview", 0)
# Short titles: the stat tiles are narrow
stat("CPU", f'100 * (1 - avg(rate(node_cpu_seconds_total{{{NODE},mode="idle"}}[$__rate_interval])))',
     "percent", 0, 1, thresholds=pct_steps, decimals=1)
stat("Memory", f'100 * (1 - node_memory_MemAvailable_bytes{{{NODE}}} / node_memory_MemTotal_bytes{{{NODE}}})',
     "percent", 4, 1, thresholds=pct_steps, decimals=1)
stat("Disk",
     f'max(100 * (1 - node_filesystem_avail_bytes{{{NODE},{DATA_DISK}}} / node_filesystem_size_bytes{{{NODE},{DATA_DISK}}}))',
     "percent", 8, 1, thresholds=pct_steps, decimals=1)
stat("Cores", CORES, "none", 12, 1, decimals=0, color_mode="none")
stat("Uptime", f'time() - node_boot_time_seconds{{{NODE}}}', "s", 16, 1, decimals=0, color_mode="none")
stat("Healthy", 'sum(probe_success{job="app-health"}) or vector(0)', "none", 20, 1, decimals=0,
     mappings=[{"type": "value", "options": {"4": {"text": "4 / 4"}}}],
     thresholds=[{"color": "red", "value": None}, {"color": "#EAB839", "value": 1}, {"color": "green", "value": 4}])

# ---- CPU
row("CPU", 5)
timeseries("CPU total usage",
           [target(f'100 * (1 - avg(rate(node_cpu_seconds_total{{{NODE},mode="idle"}}[$__rate_interval])))', "total")],
           "percent", 0, 6, w=8, maxv=100, desc="Share of all CPU time not idle")
timeseries("CPU usage per core",
           [target(f'100 * (1 - rate(node_cpu_seconds_total{{{NODE},mode="idle"}}[$__rate_interval]))', "core {{cpu}}")],
           "percent", 8, 6, w=8, maxv=100, fill=0, legend_calcs=("mean", "max"))
timeseries("CPU usage breakdown",
           [target(f'100 * sum by (mode) (rate(node_cpu_seconds_total{{{NODE},mode!="idle"}}[$__rate_interval])) / scalar({CORES})',
                   "{{mode}}")],
           "percent", 16, 6, w=8, stack=True, fill=40,
           desc="Where CPU time goes: user (apps), system (kernel), iowait (waiting on disk), irq/softirq, steal (hypervisor)")

# ---- Memory
row("Memory", 14)
# used + available = total (stacked); cache is part of "available" and drawn as its own line
not_stacked_line = [{"id": "custom.stacking", "value": {"mode": "none", "group": "A"}},
                    {"id": "custom.fillOpacity", "value": 0}]
timeseries("Memory usage",
           [target(f'node_memory_MemTotal_bytes{{{NODE}}} - node_memory_MemAvailable_bytes{{{NODE}}}', "used", "A"),
            target(f'node_memory_MemAvailable_bytes{{{NODE}}}', "available", "B"),
            target(f'node_memory_Cached_bytes{{{NODE}}} + node_memory_Buffers_bytes{{{NODE}}}', "of which cache + buffers", "C")],
           "bytes", 0, 15, w=12, stack=True, fill=40,
           desc="Used + available = total. Cache and buffers are reclaimable, so they count as available.",
           overrides=[
               {"matcher": {"id": "byName", "options": "used"},
                "properties": [{"id": "color", "value": {"mode": "fixed", "fixedColor": "orange"}}]},
               {"matcher": {"id": "byName", "options": "available"},
                "properties": [{"id": "color", "value": {"mode": "fixed", "fixedColor": "green"}}]},
               {"matcher": {"id": "byName", "options": "of which cache + buffers"},
                "properties": not_stacked_line + [
                    {"id": "custom.lineStyle", "value": {"fill": "dash", "dash": [10, 10]}},
                    {"id": "color", "value": {"mode": "fixed", "fixedColor": "blue"}}]}])
timeseries("Memory used %",
           [target(f'100 * (1 - node_memory_MemAvailable_bytes{{{NODE}}} / node_memory_MemTotal_bytes{{{NODE}}})', "used %"),
            target(f'100 * (1 - node_memory_SwapFree_bytes{{{NODE}}} / (node_memory_SwapTotal_bytes{{{NODE}}} > 0))', "swap used %", "B")],
           "percent", 12, 15, w=12, maxv=100)

# ---- Network
row("Network", 23)
net_dev = 'device!~"lo|veth.*|docker.*|br-.*"'
timeseries("Network traffic (receive up, transmit down)",
           [target(f'8 * rate(node_network_receive_bytes_total{{{NODE},{net_dev}}}[$__rate_interval])', "{{device}} receive", "A"),
            target(f'8 * rate(node_network_transmit_bytes_total{{{NODE},{net_dev}}}[$__rate_interval])', "{{device}} transmit", "B")],
           "bps", 0, 24, w=12, fill=20,
           overrides=[{"matcher": {"id": "byRegexp", "options": ".*transmit"},
                       "properties": [{"id": "custom.transform", "value": "negative-Y"}]}])
timeseries("Network packets and errors",
           [target(f'rate(node_network_receive_packets_total{{{NODE},{net_dev}}}[$__rate_interval])', "{{device}} packets in", "A"),
            target(f'rate(node_network_transmit_packets_total{{{NODE},{net_dev}}}[$__rate_interval])', "{{device}} packets out", "B"),
            target(f'rate(node_network_receive_errs_total{{{NODE},{net_dev}}}[$__rate_interval]) + rate(node_network_transmit_errs_total{{{NODE},{net_dev}}}[$__rate_interval])',
                   "{{device}} errors", "C")],
           "pps", 12, 24, w=12, fill=0)
# Panels' min 0 does not suit negative-Y traffic
panels[-2]["fieldConfig"]["defaults"].pop("min")

# ---- Services
row("Services", 32)
panels.append({
    "type": "state-timeline", "title": "Service health (from outside, every 15 s)", "id": nid(), "datasource": DS,
    "gridPos": {"h": 8, "w": 12, "x": 0, "y": 33},
    "targets": [target('probe_success{job=~"app-health|jenkins-health"}', "{{service}} / {{platform}}")],
    "fieldConfig": {"defaults": {"color": {"mode": "thresholds"},
                                 "thresholds": {"mode": "absolute", "steps": [{"color": "red", "value": None},
                                                                              {"color": "green", "value": 1}]},
                                 "mappings": [{"type": "value", "options": {"0": {"text": "DOWN", "color": "red"},
                                                                            "1": {"text": "UP", "color": "green"}}}]},
                    "overrides": []},
    "options": {"showValue": "never", "mergeValues": True, "rowHeight": 0.8, "legend": {"showLegend": False}},
})
timeseries("Health check response time",
           [target('probe_duration_seconds{job=~"app-health|jenkins-health"}', "{{service}} / {{platform}}")],
           "s", 12, 33, w=12, fill=0)

dashboard = {
    "uid": "java-cicd-node",
    "title": "Java CI/CD: node and services",
    "description": "Host CPU, memory and network from node-exporter; health of the deployed services from blackbox probes.",
    "tags": ["java-cicd", "node-exporter", "blackbox"],
    "timezone": "browser",
    "editable": False,
    "graphTooltip": 1,
    "refresh": "30s",
    "time": {"from": "now-1h", "to": "now"},
    "schemaVersion": 41,
    "version": 1,
    "panels": panels,
    "templating": {"list": []},
    "annotations": {"list": []},
    "links": [],
}

with open(sys.argv[1], "w", encoding="utf-8", newline="\n") as f:
    json.dump(dashboard, f, indent=2)
    f.write("\n")
print(f"{len([p for p in panels if p['type'] != 'row'])} panels written")
