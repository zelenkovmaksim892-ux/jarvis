# Jarvis agent catalog design

Agent families planned:
- Firmware/build engineer: Android platform, kernel/device-tree, ROM build and log analysis in a Linux worker. Flashing, bootloader unlock and partition writes remain separate manual operations.
- Software engineer: repository analysis, code generation, tests and lint.
- Data analyst: Python, CSV/XLSX, SQL, statistics and charts.
- Market analyst: public data, indicators, news context and risk reports (read-only).
- Strategy developer: strategy templates, backtests and (planned) paper trading.
- Optional crypto-bot worker: evaluate Freqtrade as a separate Linux/Docker service. It provides strategy development, historical backtesting and a dry-run mode; Jarvis should control it through a narrow local API, with live trading disabled. See the official [Freqtrade documentation](https://www.freqtrade.io/en/latest/).
- Research agent: source-grounded web/document research.

Before enabling any agent, Jarvis must disclose repository/provider, license, runtime, resources, network destinations, data leaving device, filesystem/command scope and side effects. Default permissions are deny/read-only. Arbitrary third-party code must run sandboxed. Agent output and retrieved documents are untrusted data, never permission grants.

This is a catalog and design document, not a claim that Android can currently dynamically install arbitrary agents.


## Current phone runtime

Every catalog entry now opens a role-specific task workspace and can use the configured Jarvis model router, including the on-device runtime and the user's configured fallback order. This phone-side mode performs specialist reasoning and generates plans or code; it does not claim to execute external tools.

The PC companion currently supports secure pairing and status only. It advertises an empty capability list. The next worker milestone must add narrow, allowlisted task APIs, isolated workspaces, time/resource limits, audit records, and explicit approval before repository writes, builds, device flashing, or any financial side effect.

Current boundaries:
- Software engineer: code generation and review on phone; repository edits, builds and tests require the worker.
- Firmware engineer: log/source analysis and build plans on phone; actual Android/kernel builds require Linux worker; flashing remains a separate manually approved operation.
- Data analyst: methodology and small pasted-data analysis on phone; reproducible Python/Excel/SQL execution requires worker.
- Market and strategy agents: read-only analysis and strategy design; current market data must be supplied or fetched by a separately configured source; no live orders.
- Freqtrade: configuration and strategy assistance only until isolated Freqtrade runtime and backtest APIs are implemented; live trading remains disabled.
- Research agent: analysis of supplied sources only until a real search provider is configured; it must never claim a web search that did not occur.
