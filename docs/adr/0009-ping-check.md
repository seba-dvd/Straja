# ADR 0009: Ping check through the system command

- **Status:** accepted
- **Date:** 2026-12-24

## Context
Many home devices have no open port, so TCP and HTTP checks cannot watch them. Two ways to see that such a device is
switched on were measured from the monitor-service container on Docker Desktop for Windows:

| Target | TCP to a closed port | Ping |
|---|---|---|
| Device that is on | refused after 3-9 s | answered |
| Unused address on a local network | also ended without a timeout, after 26 s | no answer |
| Unused address on the internet | timed out | no answer |

A refused connection therefore does not prove that a device is on: Docker Desktop's network layer refuses it too.

## Decision
- A `PING` check sends one ICMP echo request with the system's `ping` and is UP only when the output has a TTL, which
  only a real reply prints.
- `InetAddress.isReachable` is not used: without root it falls back to TCP and counts "refused" as reachable.
- The container needs no extra rights: the kernel allows unprivileged ICMP sockets (`ping_group_range`).
- The allowlist applies as for every check. The process gets a resolved address as an argument, never the host text,
  and no shell is involved.

## Consequences
- One short process per check run. Fine for the tens of devices Straja is made for.
- Windows PCs ignore ping by default and phones ignore it while asleep, so the dashboard says so next to the option.
- One lost packet is one failure; the failure threshold (3 by default) keeps that from opening an incident.
