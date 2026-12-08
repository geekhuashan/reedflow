# Design System: ReedFlow — Pure Achromatic Monochrome Gray

**Project ID:** `13613761752063978435`
**Display Name:** `Pure Monochrome Gray`

## 1. Visual Theme & Atmosphere

An ultra-restrained, 100% achromatic matte-gray reading interface directly inspired by classic macOS/iOS minimalist RSS readers. **Zero brand accent color**: there are no colored buttons, no brown/blue/orange UI chrome, and **no white inset card containers** wrapping lists. Every screen uses calm, flat, layered matte neutral grays with whisper-thin hairlines or pure whitespace separation, allowing the tiny 16px feed favicons and compact 56px square article thumbnails to be the only splashes of natural color on screen.

## 2. Three-Tier Matte Gray Palette & Roles

- **Navigation Stone Gray** (`#EBEBEB`) — Flat matte gray ground for the Subscriptions directory screen (matching a classic sidebar surface); list rows sit directly on `#EBEBEB` with zero white card boxes.
- **Timeline Paper Gray** (`#F6F6F6`) — Flat light cool-neutral gray canvas for the Article Timeline screen; rows sit directly on `#F6F6F6` without card borders.
- **Reader Sheet Off-White** (`#FAFAFA`) — Ultra-clean, low-glare reading canvas for long-form articles.
- **Selected Row Highlight** (`#E2E2E4` on `#EBEBEB`, `#EAEAEA` on `#F6F6F6`) — Flat `6px`-rounded subtle gray fill for active/pressed list rows and the active bottom `[ ● UNREAD ]` capsule.
- **Primary Charcoal Ink** (`#1F1F1F`) — Bold app/folder headers (`Reader`, `中文资讯`), unread article titles, active monochrome icons, and article headlines.
- **Body Reading Ink** (`#333333`) — Clean, comfortable dark charcoal for CJK and English long-form paragraphs.
- **Secondary Slate Gray** (`#6E6E73`) — Folder names, feed names, and 2-line article excerpts.
- **Muted Metadata Pewter** (`#98989D`) — Uppercase date section headers (`FRIDAY, OCTOBER 2, 2026`), `Syncing...` status text, right-aligned unread counts (`9,015`, `218`), and `3:00 PM` timestamps.
- **Whisper Hairline** (`#E0E0E2`) — Optional `0.5px` subtle divider between date groups and toolbars; zero drop shadows anywhere.

## 3. Open-Source CJK Typography & Lightweight Delivery (100% SIL OFL 1.1)

To keep the Google Play `.aab` download lightweight (~8–10 MB) while eliminating the blocky look of default Android `Noto Sans CJK` (`700` bold), ReedFlow splits UI and Reader typography with on-demand font caching:

- **UI & Timeline Lists (System / Clean Sans-Serif + Strict `500` Medium Weight Discipline):**
  - Navigation directories, folder lists, and timeline rows use crisp sans-serif (`Inter` + clean system CJK sans; optional sync with downloaded `LXGW Neo XiHei`).
  - **Anti-Muddiness CJK Weight Rule:** **NEVER** apply `700` (`Bold`) or `800` to Chinese UI headers or timeline article titles. Unread article titles strictly use **`500` (`Medium`)** with `+0.015em` letter-spacing and `1.45` line-height; folder headers use `600` (`SemiBold`); read titles, feed names, and summaries use `400` (`Regular`).
- **Long-Form Article Reader — Built-in `霞鹜文楷` Default + On-Demand Open-Source Font Cache:**
  1. **内置默认：`霞鹜文楷屏幕阅读版` (`LXGW WenKai Screen`, SIL OFL 1.1, bundled in `app/src/main/res/font/`):** Zero-network out-of-the-box default for article headlines (`24px`, `1.42` line-height) and long-form body copy (`17.5px`, `1.88` line-height).
  2. **按需下载缓存（On-Demand Cached in `filesDir/fonts/` via `Font(File)`）：**
     - **`霞鹜新晰黑` (`LXGW Neo XiHei`, SIL OFL 1.1):** Clean modern humanist sans-serif downloaded once on first tap (`↓`) and cached offline permanently.
     - **`思源宋体` (`Source Han Serif SC` / `Noto Serif SC`, SIL OFL 1.1) + `Literata`:** Magazine-grade editorial serif downloaded once on first tap (`↓`) and cached offline permanently.
  3. **系统字体 (`System Sans`):** Zero-overhead fallback option.

## 4. Signature Flat Component Patterns

- **Flat Directory Rows (No Cards):** Collapsible folder rows with a tiny left chevron (`⌄ 中文资讯` + right tabular count `1,175`), indented feed rows with `16x16px` `4px`-rounded real colored favicons (`少数派` red `π` circle, `小众软件`, `爱范儿`, `知乎日报`, `阮一峰的网络日志`) and right-aligned muted gray counts (`218`, `384`, `269`, `9`).
- **Date-Grouped Flat Timeline Rows:** Left `16x16px` feed favicon aligned beside the top metadata line (`少数派` left, `3:00 PM` right), middle bold dark title, bottom 2-line gray excerpt, and a `56x56px` `4px`-rounded square article thumbnail aligned on the right when an image is present.
- **Minimalist Bottom 3-Icon Filter Strip:** Ultra-thin `#F6F6F6` bottom strip (`48px` height, `0.5px` `#E2E2E4` top hairline) housing three tiny centered monochrome items: outline/solid star `★`, active light-gray pill `[ ● UNREAD ]` (`#E6E6E8` pill, `6px` dark charcoal dot + `10px` uppercase tracked `UNREAD` in `#1F1F1F`), and minimal feed-lines icon `☰`.
- **Monochrome Reader Top Toolbar:** Clean `#FAFAFA` top bar with left back/close button and four subtle `18px` dark-gray outline controls on the right: `○` (unread circle toggle), `☆` (star outline), `BR` (compact monochrome Bionic Reading text glyph), and `☰` (Readability full-text toggle).
