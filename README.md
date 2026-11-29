# ASTRA AD SHIELD

## Android DNS Ad & Tracker Filter

**ASTRA AD SHIELD** is a lightweight, privacy-focused Android application that provides system-wide ad and tracker blocking through DNS-based filtering. By routing DNS queries through custom blocklists, it prevents advertisements and tracking domains from resolving across all apps on the device — no root required.

---

## Features

- **System-Wide Protection** — Blocks ads and trackers across all apps, not just within browsers
- **DNS-Based Filtering** — No need to configure proxy settings or grant accessibility permissions
- **Low Resource Usage** — Minimal battery and memory footprint thanks to DNS-only approach
- **Custom Blocklists** — Supports integration with community-maintained blocklist sources
- **Privacy-First** — No personal data collection; the app operates entirely on-device
- **Open Source** — Source code available for audit and community contribution

---

## How It Works

ASTRA AD SHIELD uses DNS-over-HTTPS (DoH) to resolve domain queries through filtered DNS servers. When an app attempts to connect to a known ad or tracker domain, the DNS server returns a null response, effectively blocking the request before any data is transferred.

---

## Honest Limitations

While DNS-based filtering is effective for many use cases, it has inherent limitations that users should be aware of:

1. **HTTPS SNI Inspection** — Some ad content is served from the same domain as legitimate content. DNS-level filtering cannot distinguish between ad and non-ad content on shared domains, meaning some ad formats (e.g., in-app banners loaded from the same CDN) may still appear.

2. **No IP-Level Blocking** — Unlike VPN or proxy solutions, DNS filtering does not block the underlying IP address. Determined advertisers may still deliver content by hosting ads on non-blocklisted domains or IPs.

3. **Breaking Legitimate Services** — Aggressive blocklists may inadvertently block legitimate services that rely on ad-supported infrastructure (e.g., analytics, content delivery). Users may need to customize blocklists or add exceptions.

4. **No Content Modification** — Unlike ad-blocking extensions (e.g., uBlock Origin), DNS filtering cannot rewrite page content, hide specific elements, or block video pre-roll ads served from the same domain.

5. **Dependent on DNS Provider** — The effectiveness and reliability depend on the upstream DNS provider. If the DNS provider itself does not honor blocklists or experiences outages, filtering stops.

6. **IPv6 Gaps** — Depending on configuration, IPv6 DNS queries may bypass filter lists if the upstream DNS provider does not support IPv6 filtering.

For comprehensive ad blocking, DNS filtering should be viewed as one layer of defense, not a complete solution.

---

## Installation & Setup

1. Download the latest APK from the [Releases](https://github.com/KRYZENSYS/Astra-Ad-Shield/releases) page
2. Install on your Android device (enable "Install from Unknown Sources" if prompted)
3. Grant the required VPN permission (Android's VPN API is used to route DNS traffic)
4. Select your preferred blocklist and enable the filter

---

## Supported Blocklists

- [AdGuard DNS Filter](https://adguard.com/en/blog/adguard-dns-filters.html)
- [StevenBlack Hosts](https://github.com/StevenBlack/hosts)
- [Custom blocklists](https://github.com/KRYZENSYS/Astra-Ad-Shield/wiki)

---

## Contributing

Contributions are welcome! Please feel free to submit a Pull Request.

---

## License

This project is licensed under the [MIT License](LICENSE).

---

*ASTRA AD SHIELD — Protecting your privacy, one DNS query at a time.*
