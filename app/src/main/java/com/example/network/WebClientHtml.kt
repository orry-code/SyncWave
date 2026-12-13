package com.example.network

object WebClientHtml {
  fun buildHtml(roomCode: String, wsPort: Int, httpPort: Int = 8765): String = """
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0, viewport-fit=cover" />
  <meta name="referrer" content="strict-origin-when-cross-origin" />
  <meta name="theme-color" content="#0e1013" />
  <title>SyncWave · Room $roomCode</title>
  <link rel="preconnect" href="https://fonts.googleapis.com" />
  <link rel="preconnect" href="https://fonts.gstatic.com" crossorigin />
  <link href="https://fonts.googleapis.com/css2?family=Inter:wght@400;500;600;700&family=JetBrains+Mono:wght@500;700&family=Space+Grotesk:wght@600;700&display=swap" rel="stylesheet" />
  <style>
    :root {
      /* Dynamic Adaptive Material 3 Expressive Tokens (crossfade cleanly per track) */
      --bg: #0c0f14;
      --surface-lowest: #0c0f14;
      --surface-low: rgba(18, 22, 28, 0.78);
      --surface: #171b22;
      --surface-high: rgba(34, 39, 49, 0.86);
      --surface-highest: rgba(50, 57, 70, 0.92);
      --primary: #d8dde8;
      --on-primary: #14171d;
      --primary-container: rgba(54, 62, 76, 0.92);
      --on-primary-container: #f1f5fb;
      --secondary: #b8bdc8;
      --secondary-container: rgba(44, 50, 62, 0.88);
      --on-secondary-container: #e8ecf4;
      --tertiary: #e6ebf4;
      --on-tertiary: #14171d;
      --tertiary-container: rgba(59, 64, 74, 0.88);
      --on-tertiary-container: #f1f4fa;
      --on-surface: #eff2f7;
      --on-surface-variant: #b3bac7;
      --outline: rgba(255, 255, 255, 0.22);
      --outline-variant: rgba(255, 255, 255, 0.12);

      /* Semantic Live Status Accents */
      --ready: #7de3b8;
      --ready-dim: rgba(125, 227, 184, 0.16);
      --warn: #f4c16d;
      --warn-dim: rgba(244, 193, 109, 0.16);
      --error: #ff8a9c;
      --error-dim: rgba(255, 138, 156, 0.18);
      --error-solid: #e54865;
      --on-error-solid: #ffffff;

      /* M3 Expressive Radii & Motion */
      --radius-sm: 14px;
      --radius-md: 20px;
      --radius-lg: 28px;
      --radius-xl: 32px;
      --radius-pill: 999px;
      --spring: cubic-bezier(0.2, 1.32, 0.36, 1);
      --ease-std: cubic-bezier(0.2, 0, 0, 1);
      --color-fade: 680ms cubic-bezier(0.22, 1, 0.36, 1);
      --player-aspect: 16 / 9;

      --font-display: 'Space Grotesk', system-ui, -apple-system, BlinkMacSystemFont, 'Segoe UI', sans-serif;
      --font-body: 'Inter', system-ui, -apple-system, BlinkMacSystemFont, 'Segoe UI', sans-serif;
      --font-mono: 'JetBrains Mono', ui-monospace, SFMono-Regular, Menlo, monospace;
    }

    * {
      box-sizing: border-box;
      -webkit-tap-highlight-color: transparent;
    }

    html, body {
      margin: 0;
      padding: 0;
      min-height: 100%;
      background-color: var(--bg);
      color: var(--on-surface);
      font-family: var(--font-body);
      line-height: 1.45;
      overflow-x: hidden;
    }

    /* Dual Crossfading Blurred Cover Artwork Backdrop */
    .ambient-backdrop {
      position: fixed;
      inset: 0;
      z-index: 0;
      pointer-events: none;
      overflow: hidden;
      background:
        radial-gradient(65% 55% at 20% 15%, rgba(208, 212, 220, 0.10), transparent 72%),
        radial-gradient(58% 48% at 85% 24%, rgba(169, 175, 185, 0.08), transparent 72%),
        var(--bg);
    }
    .bg-art-layer {
      position: absolute;
      inset: -44px;
      width: calc(100% + 88px);
      height: calc(100% + 88px);
      object-fit: cover;
      filter: blur(56px) saturate(1.38) brightness(0.42);
      transform: scale(1.12);
      opacity: 0;
      transition: opacity 780ms ease;
      will-change: opacity;
    }
    .bg-art-layer.visible {
      opacity: 0.94;
    }
    .bg-scrim {
      position: absolute;
      inset: 0;
      background:
        radial-gradient(circle at 28% 25%, transparent 15%, rgba(8, 10, 14, 0.42) 85%),
        linear-gradient(180deg, rgba(8, 10, 14, 0.34) 0%, rgba(8, 10, 14, 0.56) 60%, rgba(7, 9, 13, 0.78) 100%);
    }

    .page-shell {
      position: relative;
      z-index: 1;
      min-height: 100vh;
      display: flex;
      flex-direction: column;
    }

    /* Top Sticky App Promotion Bar */
    .download-bar {
      position: sticky;
      top: 0;
      z-index: 50;
      background: rgba(12, 15, 20, 0.72);
      border-bottom: 1px solid var(--outline-variant);
      backdrop-filter: blur(22px);
      -webkit-backdrop-filter: blur(22px);
      flex-shrink: 0;
    }
    .download-bar-inner {
      max-width: 1360px;
      margin: 0 auto;
      padding: 10px 16px;
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 12px;
      flex-wrap: wrap;
    }
    .brand-lockup {
      display: flex;
      align-items: center;
      gap: 10px;
      min-width: 0;
      flex: 1 1 200px;
    }
    .brand-badge {
      width: 38px;
      height: 38px;
      border-radius: 14px;
      background: linear-gradient(135deg, var(--primary-container), var(--surface-high));
      border: 1px solid rgba(255, 255, 255, 0.14);
      display: grid;
      place-items: center;
      color: var(--on-primary-container);
      flex-shrink: 0;
      box-shadow: 0 6px 18px rgba(0, 0, 0, 0.28);
      transition: background var(--color-fade), color var(--color-fade);
    }
    .download-bar-info { min-width: 0; }
    .download-bar-title {
      font-family: var(--font-display);
      font-size: 15px;
      font-weight: 700;
      letter-spacing: -0.02em;
      color: var(--on-surface);
      white-space: nowrap;
      overflow: hidden;
      text-overflow: ellipsis;
    }
    .download-bar-sub {
      font-size: 12px;
      color: var(--on-surface-variant);
      white-space: nowrap;
      overflow: hidden;
      text-overflow: ellipsis;
    }
    .download-bar-actions {
      display: flex;
      gap: 8px;
      align-items: center;
      flex-shrink: 0;
    }

    .pill-btn {
      display: inline-flex;
      align-items: center;
      justify-content: center;
      gap: 6px;
      min-height: 40px;
      padding: 8px 16px;
      border-radius: var(--radius-pill);
      font-family: var(--font-display);
      font-size: 13px;
      font-weight: 700;
      text-decoration: none;
      border: none;
      cursor: pointer;
      white-space: nowrap;
      transition:
        transform 220ms var(--spring),
        background-color var(--color-fade),
        color var(--color-fade),
        border-color var(--color-fade),
        filter 160ms ease;
    }
    .pill-btn:active { transform: scale(0.95); }
    .pill-btn-tonal {
      background: var(--surface-high);
      color: var(--on-surface);
      border: 1px solid var(--outline-variant);
    }
    .pill-btn-tonal:hover { background: var(--surface-highest); }
    .pill-btn-primary {
      background: var(--primary);
      color: var(--on-primary);
    }
    .pill-btn-primary:hover { filter: brightness(1.06); }

    /* Main Responsive Container */
    .container {
      width: 100%;
      max-width: 640px;
      margin: 0 auto;
      padding: 14px 14px 36px;
      flex: 1;
      display: flex;
      flex-direction: column;
    }

    .topbar {
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 8px;
      flex-wrap: wrap;
      margin-bottom: 14px;
      flex-shrink: 0;
    }
    .topbar-left, .topbar-right {
      display: flex;
      align-items: center;
      gap: 8px;
      flex-wrap: wrap;
    }
    .status-pill {
      display: inline-flex;
      align-items: center;
      gap: 6px;
      min-height: 36px;
      padding: 6px 14px;
      border-radius: var(--radius-pill);
      font-size: 12px;
      font-weight: 600;
      background: var(--surface-high);
      color: var(--on-surface);
      border: 1px solid var(--outline-variant);
      letter-spacing: 0.01em;
      transition: background-color var(--color-fade), color var(--color-fade), border-color var(--color-fade);
    }
    .status-pill.room-pill {
      background: var(--primary-container);
      color: var(--on-primary-container);
      font-family: var(--font-mono);
      font-weight: 700;
    }
    .status-pill.ready {
      background: var(--ready-dim);
      color: var(--ready);
      border-color: rgba(125, 227, 184, 0.35);
    }
    .status-pill.warn {
      background: var(--warn-dim);
      color: var(--warn);
      border-color: rgba(244, 193, 109, 0.35);
    }
    .status-pill.relay {
      background: var(--tertiary-container);
      color: var(--on-tertiary-container);
      border-color: rgba(255, 255, 255, 0.22);
    }
    .dot-pulse {
      width: 7px;
      height: 7px;
      border-radius: 50%;
      background: currentColor;
      box-shadow: 0 0 0 3px rgba(255, 255, 255, 0.08);
    }

    /* M3 Expressive Cards */
    .card {
      background: var(--surface-low);
      border: 1px solid var(--outline-variant);
      border-radius: var(--radius-lg);
      padding: 18px;
      margin-bottom: 14px;
      backdrop-filter: blur(22px);
      -webkit-backdrop-filter: blur(22px);
      box-shadow: 0 14px 36px rgba(0, 0, 0, 0.28);
      transition: border-color var(--color-fade), background-color var(--color-fade);
    }
    .card-xl { border-radius: var(--radius-xl); }
    .card-header {
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 12px;
      margin-bottom: 14px;
    }
    .card-title-group {
      display: flex;
      align-items: center;
      gap: 10px;
      min-width: 0;
    }
    .squircle-icon {
      width: 40px;
      height: 40px;
      border-radius: 14px;
      background: var(--secondary-container);
      color: var(--on-secondary-container);
      display: grid;
      place-items: center;
      flex-shrink: 0;
      transition: background-color var(--color-fade), color var(--color-fade);
    }
    .squircle-icon.primary {
      background: var(--primary-container);
      color: var(--on-primary-container);
    }
    .squircle-icon.tertiary {
      background: var(--tertiary);
      color: var(--on-tertiary);
    }
    .heading-lg {
      font-family: var(--font-display);
      font-size: 22px;
      font-weight: 700;
      letter-spacing: -0.02em;
      margin: 0;
      color: var(--on-surface);
    }
    .heading-md {
      font-family: var(--font-display);
      font-size: 17px;
      font-weight: 700;
      letter-spacing: -0.015em;
      margin: 0;
      color: var(--on-surface);
    }
    .muted-sub {
      font-size: 13px;
      color: var(--on-surface-variant);
      margin: 2px 0 0;
    }
    .mono { font-family: var(--font-mono); }

    .join-card-wrap {
      max-width: 520px;
      width: 100%;
      margin: 28px auto 0;
    }

    /* Inputs & Sliders */
    .text-field {
      width: 100%;
      min-height: 48px;
      background: var(--surface-high);
      border: 1px solid var(--outline);
      border-radius: 18px;
      padding: 12px 16px;
      color: var(--on-surface);
      font-family: var(--font-body);
      font-size: 15px;
      outline: none;
      transition: border-color 220ms ease, background-color 220ms ease;
    }
    .text-field:focus {
      border-color: var(--primary);
      background: var(--surface-highest);
    }
    .text-field::placeholder { color: var(--on-surface-variant); }

    input[type="range"] {
      width: 100%;
      height: 6px;
      accent-color: var(--primary);
      cursor: pointer;
      transition: accent-color var(--color-fade);
    }

    /* Expressive Buttons & Connected Button Groups with smooth color crossfades */
    .btn {
      width: 100%;
      min-height: 48px;
      border: none;
      border-radius: var(--radius-pill);
      padding: 12px 18px;
      font-family: var(--font-display);
      font-size: 15px;
      font-weight: 700;
      cursor: pointer;
      display: inline-flex;
      align-items: center;
      justify-content: center;
      gap: 8px;
      text-decoration: none;
      transition:
        transform 220ms var(--spring),
        background-color var(--color-fade),
        color var(--color-fade),
        border-color var(--color-fade),
        filter 160ms ease,
        opacity 160ms ease;
    }
    .btn:active:not(:disabled) { transform: scale(0.96); }
    .btn:disabled { opacity: 0.42; cursor: not-allowed; }
    .btn-primary {
      background: var(--primary);
      color: var(--on-primary);
    }
    .btn-primary:hover:not(:disabled) { filter: brightness(1.06); }
    .btn-tonal {
      background: var(--surface-high);
      color: var(--on-surface);
      border: 1px solid var(--outline-variant);
    }
    .btn-tonal:hover:not(:disabled) { background: var(--surface-highest); }
    .btn-secondary {
      background: var(--secondary-container);
      color: var(--on-secondary-container);
    }
    .btn-secondary:hover:not(:disabled) { filter: brightness(1.08); }
    .btn-tertiary {
      background: var(--primary);
      color: var(--on-primary);
    }
    .btn-danger {
      background: var(--error-dim);
      color: var(--error);
      border: 1px solid rgba(255, 138, 156, 0.36);
    }
    .btn-danger:hover:not(:disabled) {
      background: rgba(255, 138, 156, 0.28);
    }
    .btn-delete-all {
      width: 100%;
      min-height: 46px;
      padding: 10px 18px;
      margin-bottom: 12px;
      font-size: 14px;
    }
    .btn-sm {
      width: auto;
      min-height: 40px;
      padding: 8px 14px;
      font-size: 13px;
    }
    .icon-btn {
      width: 44px;
      min-width: 44px;
      height: 44px;
      padding: 0;
      border-radius: 50%;
    }

    /* M3 Expressive Connected Button Group */
    .connected-group {
      display: flex;
      gap: 4px;
      align-items: stretch;
      width: 100%;
    }
    .connected-btn {
      min-height: 52px;
      border-radius: 12px;
      padding: 10px 12px;
    }
    .connected-btn.leading {
      border-top-left-radius: var(--radius-pill);
      border-bottom-left-radius: var(--radius-pill);
    }
    .connected-btn.trailing {
      border-top-right-radius: var(--radius-pill);
      border-bottom-right-radius: var(--radius-pill);
    }
    .connected-readout {
      min-height: 52px;
      border-radius: 12px;
      background: var(--primary-container);
      color: var(--on-primary-container);
      display: grid;
      place-items: center;
      font-family: var(--font-mono);
      font-weight: 700;
      font-size: 15px;
      transition: background-color var(--color-fade), color var(--color-fade);
    }

    .row { display: flex; gap: 10px; align-items: center; }

    .unlock-card {
      background: var(--primary-container);
      border: 1px solid rgba(255, 255, 255, 0.20);
    }

    /* Countdown Banner with M3 Expressive Progress Bar */
    .countdown-banner {
      background: var(--primary-container);
      border: 1px solid rgba(255, 255, 255, 0.16);
      border-radius: var(--radius-lg);
      padding: 14px 18px;
      margin-bottom: 14px;
      display: none;
      transition: background-color var(--color-fade), border-color var(--color-fade);
    }
    .countdown-head {
      display: flex;
      justify-content: space-between;
      align-items: center;
      gap: 12px;
    }
    .countdown-title {
      display: flex;
      align-items: center;
      gap: 8px;
      font-family: var(--font-display);
      font-size: 16px;
      font-weight: 700;
      color: var(--on-primary-container);
    }
    .countdown-clock {
      font-family: var(--font-mono);
      font-size: 22px;
      font-weight: 700;
      color: var(--primary);
    }
    .progress-track {
      width: 100%;
      height: 6px;
      border-radius: var(--radius-pill);
      background: rgba(0, 0, 0, 0.35);
      overflow: hidden;
      margin: 10px 0 8px;
    }
    .progress-fill {
      height: 100%;
      width: 0%;
      border-radius: var(--radius-pill);
      background: var(--primary);
      transition: width 80ms linear, background-color var(--color-fade);
    }

    /* Player Box - smooth dynamic aspect ratio matching artwork or video */
    #player-wrap {
      position: relative;
      width: 100%;
      max-width: 460px;
      aspect-ratio: var(--player-aspect);
      border-radius: var(--radius-md);
      overflow: hidden;
      background: #000;
      margin: 0 auto 14px;
      border: 1px solid rgba(255, 255, 255, 0.08);
      transition: aspect-ratio 420ms var(--ease-std);
    }
    #player, #nativePlayer {
      position: absolute;
      inset: 0;
      width: 100%;
      height: 100%;
      border: 0;
      background: #000;
      z-index: 2;
    }
    #nativePlayer {
      object-fit: contain;
    }
    #nativePlayer.media-inactive {
      opacity: 0;
      pointer-events: none;
      z-index: 1;
    }
    #playerCoverArt {
      position: absolute;
      inset: 0;
      width: 100%;
      height: 100%;
      object-fit: cover;
      z-index: 4;
      pointer-events: none;
      transition: opacity 320ms ease;
    }
    .player-overlay-chip {
      position: absolute;
      left: 12px;
      bottom: 12px;
      z-index: 6;
      padding: 5px 11px;
      border-radius: var(--radius-pill);
      background: rgba(12, 15, 20, 0.84);
      border: 1px solid rgba(255, 255, 255, 0.14);
      backdrop-filter: blur(10px);
      font-size: 11px;
      font-family: var(--font-mono);
      color: var(--on-surface);
      pointer-events: none;
    }

    .track-title {
      font-family: var(--font-display);
      font-size: 20px;
      font-weight: 700;
      letter-spacing: -0.015em;
      color: var(--on-surface);
      overflow: hidden;
      text-overflow: ellipsis;
      white-space: nowrap;
    }
    .track-sub {
      font-size: 13px;
      color: var(--on-surface-variant);
      margin-top: 2px;
      margin-bottom: 12px;
      overflow: hidden;
      text-overflow: ellipsis;
      white-space: nowrap;
    }
    .seek-times {
      display: flex;
      justify-content: space-between;
      font-family: var(--font-mono);
      font-size: 11px;
      color: var(--on-surface-variant);
      margin-top: 4px;
      margin-bottom: 12px;
    }

    /* M3 Expressive Segmented Tabs */
    .tabs {
      display: grid;
      grid-template-columns: repeat(3, 1fr);
      gap: 6px;
      padding: 5px;
      background: var(--surface-low);
      border: 1px solid var(--outline-variant);
      border-radius: var(--radius-pill);
      margin-bottom: 12px;
      flex-shrink: 0;
      backdrop-filter: blur(16px);
      -webkit-backdrop-filter: blur(16px);
    }
    .tab-btn {
      min-height: 42px;
      background: transparent;
      color: var(--on-surface-variant);
      border: none;
      border-radius: var(--radius-pill);
      padding: 8px 10px;
      font-family: var(--font-display);
      font-size: 13px;
      font-weight: 700;
      cursor: pointer;
      transition:
        background-color var(--color-fade),
        color var(--color-fade),
        transform 200ms var(--spring);
      white-space: nowrap;
      overflow: hidden;
      text-overflow: ellipsis;
    }
    .tab-btn:active { transform: scale(0.96); }
    .tab-btn.active {
      background: var(--primary);
      color: var(--on-primary);
    }

    /* Filter Chips */
    .chip-row {
      display: flex;
      gap: 8px;
      overflow-x: auto;
      padding-bottom: 6px;
      margin-bottom: 10px;
      scrollbar-width: none;
    }
    .chip-row::-webkit-scrollbar { display: none; }
    .chip {
      min-height: 36px;
      background: var(--surface-high);
      color: var(--on-surface-variant);
      border: 1px solid var(--outline-variant);
      border-radius: var(--radius-pill);
      padding: 6px 14px;
      font-family: var(--font-display);
      font-size: 12px;
      font-weight: 600;
      cursor: pointer;
      white-space: nowrap;
      transition:
        transform 200ms var(--spring),
        background-color var(--color-fade),
        color var(--color-fade),
        border-color var(--color-fade);
    }
    .chip:active { transform: scale(0.95); }
    .chip.active {
      background: var(--primary);
      color: var(--on-primary);
      border-color: var(--primary);
    }

    /* Segmented Swipeable List Rows */
    .segmented-list {
      display: flex;
      flex-direction: column;
      gap: 4px;
    }
    .swipe-row {
      position: relative;
      overflow: hidden;
      border-radius: 10px;
      touch-action: pan-y;
    }
    .swipe-row.first {
      border-top-left-radius: 20px;
      border-top-right-radius: 20px;
    }
    .swipe-row.last {
      border-bottom-left-radius: 20px;
      border-bottom-right-radius: 20px;
    }
    .swipe-row.only {
      border-radius: 20px;
    }
    .swipe-bg {
      position: absolute;
      inset: 0;
      display: flex;
      align-items: center;
      padding: 0 14px;
      opacity: 0;
      pointer-events: none;
      background: var(--primary-container);
      transition: opacity 120ms ease, background-color 140ms ease;
    }
    .swipe-bg.danger {
      background: rgba(229, 72, 101, 0.28);
    }
    .swipe-bg.danger.armed {
      background: rgba(229, 72, 101, 0.56);
    }
    .swipe-bg.add.armed {
      background: var(--primary);
    }
    .swipe-pill {
      display: inline-flex;
      align-items: center;
      gap: 6px;
      padding: 7px 12px;
      border-radius: var(--radius-pill);
      font-family: var(--font-display);
      font-size: 12px;
      font-weight: 700;
      background: rgba(255, 255, 255, 0.14);
      color: var(--on-surface);
    }
    .swipe-bg.danger.armed .swipe-pill {
      background: var(--error-solid);
      color: var(--on-error-solid);
    }
    .swipe-bg.add.armed .swipe-pill {
      background: var(--on-primary);
      color: var(--primary);
    }
    .seg-item {
      position: relative;
      z-index: 1;
      display: flex;
      align-items: center;
      gap: 12px;
      padding: 11px 13px;
      background: rgba(24, 28, 35, 0.92);
      border-radius: inherit;
      transition: background-color 160ms ease, transform 240ms var(--spring);
      user-select: none;
    }
    .seg-item.dragging {
      transition: none;
    }
    .seg-item:hover {
      background: rgba(36, 42, 52, 0.94);
    }

    .thumb {
      width: 48px;
      height: 48px;
      border-radius: 12px;
      object-fit: cover;
      background: var(--surface-highest);
      flex-shrink: 0;
    }
    .item-meta { min-width: 0; flex: 1; }
    .item-title {
      font-size: 14px;
      font-weight: 600;
      color: var(--on-surface);
      white-space: nowrap;
      overflow: hidden;
      text-overflow: ellipsis;
    }
    .item-sub {
      font-size: 12px;
      color: var(--on-surface-variant);
      white-space: nowrap;
      overflow: hidden;
      text-overflow: ellipsis;
      margin-top: 2px;
    }

    .role-badge {
      display: inline-flex;
      padding: 2px 8px;
      border-radius: var(--radius-pill);
      font-family: var(--font-mono);
      font-size: 10px;
      font-weight: 700;
      background: var(--secondary-container);
      color: var(--on-secondary-container);
      margin-left: 6px;
      vertical-align: middle;
    }
    .role-badge.host {
      background: var(--primary-container);
      color: var(--on-primary-container);
    }
    .readiness-pill {
      display: inline-flex;
      align-items: center;
      gap: 5px;
      padding: 5px 10px;
      border-radius: var(--radius-pill);
      font-size: 11px;
      font-weight: 700;
      flex-shrink: 0;
    }
    .readiness-pill.ready { background: var(--primary-container); color: var(--on-primary-container); }
    .readiness-pill.wait { background: var(--tertiary-container); color: var(--on-tertiary-container); }
    .readiness-pill.error { background: var(--error-dim); color: var(--error); }

    .status-msg {
      font-size: 12px;
      color: var(--primary);
      margin-bottom: 8px;
      min-height: 16px;
      transition: color var(--color-fade);
    }
    .empty-state {
      padding: 22px 12px;
      text-align: center;
      color: var(--on-surface-variant);
      font-size: 13px;
    }
    .hidden { display: none !important; }

    /* Responsive Canonical List-Detail Workspace for Tablets, Laptops & Monitors */
    .workspace-grid {
      display: grid;
      grid-template-columns: minmax(0, 1fr);
      gap: 16px;
      align-items: start;
    }
    .primary-pane, .secondary-pane { min-width: 0; }

    @media (min-width: 840px) {
      /* Pin viewport shell on laptop/desktop so ONLY the right-side pane scrolls independently */
      body.in-room .page-shell {
        height: 100vh;
        overflow: hidden;
      }
      .container {
        max-width: 1320px;
        padding: 16px 24px 20px;
        min-height: 0;
      }
      body.in-room .container {
        overflow: hidden;
      }
      .workspace-grid {
        grid-template-columns: minmax(380px, 1.04fr) minmax(380px, 0.96fr);
        gap: 20px;
        flex: 1;
        min-height: 0;
        align-items: stretch;
      }
      body.in-room .primary-pane {
        overflow-y: auto;
        max-height: 100%;
        padding-right: 4px;
        scrollbar-width: thin;
      }
      body.in-room .secondary-pane {
        display: flex;
        flex-direction: column;
        min-height: 0;
        height: 100%;
        overflow: hidden;
      }
      .secondary-scroll {
        flex: 1;
        min-height: 0;
        overflow-y: auto;
        padding-right: 4px;
        scrollbar-width: thin;
      }
      #player-wrap {
        max-height: 36vh;
      }
    }

    @media (min-width: 1200px) {
      .container {
        max-width: 1380px;
        padding: 18px 32px 22px;
      }
      .workspace-grid {
        grid-template-columns: minmax(460px, 1.08fr) minmax(440px, 0.92fr);
        gap: 24px;
      }
      .download-bar-inner { padding: 12px 32px; }
    }

    @media (max-width: 460px) {
      .card { padding: 14px; }
      .heading-lg { font-size: 19px; }
      .connected-btn { min-height: 48px; padding: 8px 6px; font-size: 13px; }
      .download-bar-sub { display: none; }
    }
  </style>
</head>
<body>
  <div class="ambient-backdrop" aria-hidden="true">
    <img id="bgArtA" class="bg-art-layer" alt="" />
    <img id="bgArtB" class="bg-art-layer" alt="" />
    <div class="bg-scrim"></div>
  </div>

  <div class="page-shell">
    <header class="download-bar">
      <div class="download-bar-inner">
        <div class="brand-lockup">
          <div class="brand-badge" aria-hidden="true">
            <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round">
              <path d="M4 10v4M8 7v10M12 4v16M16 7v10M20 10v4" />
            </svg>
          </div>
          <div class="download-bar-info">
            <div class="download-bar-title">SyncWave</div>
            <div class="download-bar-sub">Install Android APK for zero-drift speaker sync</div>
          </div>
        </div>
        <div class="download-bar-actions">
          <a id="topOpenAppLink" href="#" class="pill-btn pill-btn-tonal">Open App</a>
          <a href="https://github.com/orry-code/SyncWave/releases/latest" target="_blank" rel="noopener noreferrer" class="pill-btn pill-btn-primary">
            <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
              <path d="M12 3v12m0 0l-4-4m4 4l4-4M4 17v2a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-2" />
            </svg>
            Download App
          </a>
        </div>
      </div>
    </header>

    <main class="container">
      <div class="topbar">
        <div class="topbar-left">
          <div class="status-pill room-pill">ROOM <span id="roomCodeLabel">$roomCode</span></div>
          <div class="status-pill" id="deviceCountPill">0 Devices</div>
          <div class="status-pill relay hidden" id="engineBadge">YouTube Embed</div>
        </div>
        <div class="topbar-right">
          <div class="status-pill warn" id="unlockStatusPill">
            <span class="dot-pulse" aria-hidden="true"></span>
            Speakers Locked
          </div>
        </div>
      </div>

      <section id="joinCard" class="join-card-wrap">
        <div class="card card-xl">
          <div class="card-header" style="margin-bottom: 10px;">
            <div class="card-title-group">
              <div class="squircle-icon primary" aria-hidden="true">
                <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.1" stroke-linecap="round" stroke-linejoin="round">
                  <path d="M9 18V5l12-2v13" />
                  <circle cx="6" cy="18" r="3" />
                  <circle cx="18" cy="16" r="3" />
                </svg>
              </div>
              <div>
                <h1 class="heading-lg">Join SyncWave Room</h1>
                <p class="muted-sub">Millisecond-aligned playback across every device on Wi-Fi</p>
              </div>
            </div>
          </div>

          <a id="openAppLink" href="#" class="btn btn-tonal" style="margin-bottom: 12px;">Open in SyncWave App</a>
          <div style="margin-bottom: 12px;">
            <input id="nameInput" class="text-field" placeholder="Your display name (e.g. Laptop or Alex Device)" maxlength="24" onkeydown="if(event.key==='Enter') joinRoom()" />
          </div>
          <button class="btn btn-primary" onclick="joinRoom()">Connect in Browser</button>
        </div>
      </section>

      <div id="roomArea" class="workspace-grid hidden">
        <!-- LEFT / PRIMARY WORKSPACE PANE (Pinned on Desktop/Laptop) -->
        <div class="primary-pane">
          <div id="unlockGateCard" class="card unlock-card">
            <div class="card-header" style="margin-bottom: 12px;">
              <div class="card-title-group">
                <div class="squircle-icon tertiary" aria-hidden="true">
                  <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round">
                    <polygon points="11 5 6 9 2 9 2 15 6 15 11 19 11 5" />
                    <path d="M15.54 8.46a5 5 0 0 1 0 7.07" />
                    <path d="M19.07 4.93a10 10 0 0 1 0 14.14" />
                  </svg>
                </div>
                <div>
                  <h2 class="heading-md">Unlock Audio</h2>
                  <p class="muted-sub">Required once so scheduled playback auto-starts on this speaker.</p>
                </div>
              </div>
            </div>
            <button class="btn btn-tertiary" onclick="unlockSpeakers()">Tap to Unlock Speakers</button>
          </div>

          <div id="scheduleBanner" class="countdown-banner">
            <div class="countdown-head">
              <div class="countdown-title">
                <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                  <circle cx="12" cy="13" r="8" />
                  <path d="M12 9v4l2 2" />
                  <path d="M5 3L2 6M22 6l-3-3" />
                </svg>
                <span id="scheduleTitle">Scheduled PLAY</span>
              </div>
              <span class="countdown-clock" id="scheduleCountdown">0.00s</span>
            </div>
            <div class="progress-track">
              <div class="progress-fill" id="scheduleProgressFill"></div>
            </div>
            <div class="mono" id="scheduleWallTime" style="font-size:11px;color:var(--on-surface-variant);"></div>
          </div>

          <div class="card card-xl" style="margin-bottom:0;">
            <div id="player-wrap">
              <div id="player"></div>
              <video id="nativePlayer" class="media-inactive" playsinline webkit-playsinline preload="auto"></video>
              <img id="playerCoverArt" class="hidden" alt="" />
              <div id="playerOverlayChip" class="player-overlay-chip hidden"></div>
            </div>

            <div id="trackTitle" class="track-title">Ready for YouTube or YT Music</div>
            <div id="trackSub" class="track-sub">Search YT Music or paste a link in the panel</div>

            <div>
              <input id="seekSlider" type="range" min="0" max="1" step="0.5" value="0" disabled />
              <div class="seek-times">
                <span id="timeCurrent">0:00</span>
                <span id="timeDuration">0:00</span>
              </div>
            </div>

            <div class="connected-group">
              <button class="btn btn-secondary connected-btn leading" style="flex:0.85" onclick="sendPrev()" title="Previous track or restart">
                <svg width="18" height="18" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
                  <path d="M6 6h2v12H6zm3.5 6l8.5 6V6z" />
                </svg>
                <span>Prev</span>
              </button>
              <button id="playBtn" class="btn btn-primary connected-btn" style="flex:1.25" onclick="requestSchedule('PLAY')">
                <svg width="18" height="18" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
                  <path d="M8 5v14l11-7z" />
                </svg>
                <span>Play</span>
              </button>
              <button id="pauseBtn" class="btn btn-tonal connected-btn" style="flex:1" onclick="requestSchedule('PAUSE')">
                <svg width="18" height="18" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
                  <path d="M6 19h4V5H6v14zm8-14v14h4V5h-4z" />
                </svg>
                <span>Pause</span>
              </button>
              <button class="btn btn-secondary connected-btn trailing" style="flex:0.85" onclick="sendNext()" title="Next track">
                <span>Next</span>
                <svg width="18" height="18" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
                  <path d="M6 18l8.5-6L6 6v12zM16 6v12h2V6h-2z" />
                </svg>
              </button>
            </div>
          </div>
        </div>

        <!-- RIGHT / SECONDARY WORKSPACE PANE (Scrolls independently on Desktop/Laptop) -->
        <div class="secondary-pane">
          <nav class="tabs" aria-label="Workspace sections">
            <button id="tabBtnQueue" class="tab-btn active" onclick="switchTab('queue')">Queue (0)</button>
            <button id="tabBtnSearch" class="tab-btn" onclick="switchTab('search')">YT Music</button>
            <button id="tabBtnSync" class="tab-btn" onclick="switchTab('sync')">Sync & Devices</button>
          </nav>

          <div class="secondary-scroll">
            <section id="tabQueue" class="card">
              <div class="card-header" style="margin-bottom:10px;">
                <div class="card-title-group">
                  <div class="squircle-icon" aria-hidden="true">
                    <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.1" stroke-linecap="round">
                      <path d="M3 6h14M3 12h14M3 18h10M19 14v7m-3-3.5h6" />
                    </svg>
                  </div>
                  <div>
                    <h2 class="heading-md">Up Next Queue</h2>
                    <p class="muted-sub" id="queueSubLabel">Shared room playback order · Swipe right to remove</p>
                  </div>
                </div>
              </div>
              <button id="clearQueueBtn" class="btn btn-danger btn-delete-all hidden" onclick="clearQueue()">
                <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.1" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                  <path d="M3 6h18M8 6V4h8v2m-9 4v8m4-8v8m4-8v8M5 6l1 14a2 2 0 0 0 2 2h8a2 2 0 0 0 2-2l1-14" />
                </svg>
                <span>Delete all</span>
              </button>
              <div id="queueList"><div class="empty-state">Queue is empty</div></div>
            </section>

            <section id="tabSearch" class="card hidden">
              <div class="card-header" style="margin-bottom: 12px;">
                <div class="card-title-group">
                  <div class="squircle-icon primary" aria-hidden="true">
                    <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.1" stroke-linecap="round">
                      <circle cx="11" cy="11" r="7" />
                      <path d="M21 21l-4.35-4.35" />
                    </svg>
                  </div>
                  <div>
                    <h2 class="heading-md">YouTube & YT Music</h2>
                    <p class="muted-sub">Swipe right on any result to add to queue</p>
                  </div>
                </div>
              </div>

              <div class="row" style="margin-bottom: 10px;">
                <input id="searchInput" class="text-field" placeholder="Search songs, albums, or paste YouTube URL..." onkeydown="if(event.key==='Enter') runSearchOrResolve()" />
                <button class="btn btn-primary btn-sm" style="min-height:48px;padding:0 18px;" onclick="runSearchOrResolve()">Go</button>
              </div>

              <div class="chip-row" id="filterRow">
                <button class="chip active" onclick="setFilter('ALL', this)">All</button>
                <button class="chip" onclick="setFilter('SONGS', this)">Songs</button>
                <button class="chip" onclick="setFilter('ALBUMS', this)">Albums</button>
                <button class="chip" onclick="setFilter('PLAYLISTS', this)">Playlists</button>
              </div>
              <div id="searchStatus" class="status-msg"></div>
              <div id="searchResults"></div>
            </section>

            <section id="tabSync" class="hidden">
              <div class="card">
                <div class="card-header">
                  <div class="card-title-group">
                    <div class="squircle-icon primary" aria-hidden="true">
                      <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.1" stroke-linecap="round">
                        <path d="M4 21v-7M4 10V3M12 21v-9M12 8V3M20 21v-5M20 12V3M1 14h6M9 8h6M17 16h6" />
                      </svg>
                    </div>
                    <div>
                      <h2 class="heading-md">Acoustic Fine-Tune</h2>
                      <p class="muted-sub">Dial out Bluetooth or browser audio latency</p>
                    </div>
                  </div>
                  <button id="nudgeResetBtn" class="btn btn-tonal btn-sm hidden" onclick="setNudgeExact(0)">Reset</button>
                </div>

                <input id="nudgeSlider" type="range" min="-500" max="500" step="5" value="0" style="margin-bottom: 12px;" oninput="setNudgeExact(Number(this.value))" />

                <div class="connected-group" style="margin-bottom: 14px;">
                  <button class="btn btn-secondary connected-btn leading mono" style="flex:1" onclick="adjustNudge(-5)">-5ms</button>
                  <div class="connected-readout" id="nudgeValue" style="flex:1.15">0 ms</div>
                  <button class="btn btn-secondary connected-btn trailing mono" style="flex:1" onclick="adjustNudge(5)">+5ms</button>
                </div>

                <div class="row" style="justify-content: space-between; flex-wrap: wrap;">
                  <div class="mono" style="font-size:12px;color:var(--on-surface-variant);">
                    Offset <span id="offsetLabel">0ms</span> · RTT <span id="rttLabel">--</span> · Lead <span id="delayLabel">5.0s</span>
                  </div>
                  <button class="btn btn-tonal btn-sm" onclick="runNtpBurst()">Resync Clock</button>
                </div>
              </div>

              <div class="card">
                <div class="card-header">
                  <div class="card-title-group">
                    <div class="squircle-icon" aria-hidden="true">
                      <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.1" stroke-linecap="round" stroke-linejoin="round">
                        <rect x="2" y="4" width="14" height="12" rx="2" />
                        <rect x="16" y="8" width="6" height="12" rx="1.5" />
                        <path d="M6 20h6" />
                      </svg>
                    </div>
                    <div>
                      <h2 class="heading-md">Connected Devices</h2>
                      <p class="muted-sub">Live NTP clock sync & buffer readiness</p>
                    </div>
                  </div>
                </div>
                <div id="rosterList"></div>
              </div>
            </section>
          </div>
        </div>
      </div>
    </main>
  </div>

  <script>
    (function() {
      var host = window.location.hostname;
      var port = window.location.port || '$httpPort';
      var params = new URLSearchParams(window.location.search);
      var customUrl = 'syncwave://join?host=' + encodeURIComponent(host) + '&wsPort=$wsPort&httpPort=' + encodeURIComponent(port) + '&code=$roomCode';

      var webParams = new URLSearchParams(window.location.search);
      webParams.set('code', '$roomCode');
      webParams.set('wsPort', '$wsPort');
      webParams.set('web', '1');
      var fallbackUrl = window.location.protocol + '//' + host + (port ? ':' + port : '') + '/?' + webParams.toString();

      var androidIntentUrl =
        'intent://join?host=' + encodeURIComponent(host) +
        '&wsPort=$wsPort&httpPort=' + encodeURIComponent(port) +
        '&code=$roomCode#Intent;scheme=syncwave;package=com.orrycode.syncwave;S.browser_fallback_url=' +
        encodeURIComponent(fallbackUrl) + ';end';

      var isAndroid = /Android/i.test(navigator.userAgent);
      var isDesktopHost = /Win|Mac|x86_64|amd64/i.test(navigator.platform || '');
      var isChromium = /Chrome|EdgA|SamsungBrowser/i.test(navigator.userAgent);
      var preferredAppHref = (isAndroid && isChromium) ? androidIntentUrl : customUrl;

      var el = document.getElementById('openAppLink');
      var topEl = document.getElementById('topOpenAppLink');
      if (el) el.href = preferredAppHref;
      if (topEl) topEl.href = preferredAppHref;

      if (isAndroid && isChromium && !isDesktopHost && !params.has('web') && !sessionStorage.getItem('sw_intent_tried')) {
        sessionStorage.setItem('sw_intent_tried', '1');
        window.location.replace(androidIntentUrl);
      }
    })();
  </script>

  <script src="https://www.youtube.com/iframe_api" onerror="handleYtApiBlocked()"></script>
  <script>
    const ROOM_CODE = "$roomCode";
    const WS_PORT = $wsPort;
    let ws = null;
    let clientId = "web-" + Math.random().toString(36).slice(2, 8);
    let clockOffsetMs = 0;
    let manualOffsetMs = 0;
    let speakersUnlocked = false;
    let ytPlayer = null;
    let ytReady = false;
    let ytApiBlocked = false;
    let playerEngine = 'yt'; // 'yt' or 'native'
    let pendingVideoId = null;
    let activeSchedule = null;
    let activeScheduleSeq = 0;
    let scheduleWaitId = null;
    let scheduleRafId = null;
    let driftStartTimeoutId = null;
    let latestHostSync = null;
    let pendingPlayAfterUnlock = false;
    let readySentForVideo = null;
    let ntpSamples = [];
    let currentVideoId = null;
    let currentTrack = null;
    let wakeLock = null;
    let audioCtx = null;
    let primeState = null;
    let primeTimeout = null;
    let primePoll = null;
    let lastPreSeekPos = -999;
    let lastPreSeekAt = 0;
    let driftTimer = null;
    let progressTimer = null;
    let isScrubbingSeek = false;
    let currentSearchFilter = 'ALL';
    let lastSearchResults = [];
    let ntpInterval = null;
    let ytOriginErrors = 0;
    let ytFallbackTriedForVideo = null;
    let lastRelayFailureReason = '';
    let activeBgSlot = 'A';
    let lastArtAppliedUrl = '';
    let relayRetryTimer = null;
    let nativeGestureUnlocked = false;
    let nativeUnlockPromise = null;
    let nativeMidRecoveryAttempts = 0;
    let nativeStallTicks = 0;
    let lastNativeRecoveryAt = 0;
    let webAudioBuffer = null;
    let webAudioSource = null;
    let webAudioVideoId = null;
    let webAudioFetchCtrl = null;
    let webAudioIsPlaying = false;
    let webAudioStartCtxTime = 0;
    let webAudioStartOffset = 0;
    let webAudioRate = 1.0;
    let webAudioLoadSeq = 0;
    const canPlayWebmOpus = (() => {
      try {
        const v = document.createElement('video');
        return !!(v.canPlayType && (v.canPlayType('audio/webm; codecs="opus"') || v.canPlayType('video/webm; codecs="vp9, opus"')));
      } catch (_) {
        return false;
      }
    })();
    const SILENT_WAV_URI = "data:audio/wav;base64,UklGRigAAABXQVZFZm10IBIAAAABAAEARKwAAIhYAQACABAAAABkYXRhAgAAAAEA";

    function syncedNow() { return Date.now() + clockOffsetMs; }

    function esc(str) {
      return String(str || '').replace(/[&<>"']/g, function(ch) {
        return ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[ch];
      });
    }

    function fmtSec(sec) {
      const s = Math.max(0, Math.floor(Number(sec) || 0));
      const m = Math.floor(s / 60);
      const r = s % 60;
      return m + ':' + (r < 10 ? '0' : '') + r;
    }

    // Blurred background artwork crossfade + adaptive M3 Expressive button & WCAG text contrast theme
    function relativeLuminance(r, g, b) {
      const toLin = (c) => {
        const s = c / 255;
        return s <= 0.03928 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4);
      };
      return 0.2126 * toLin(r) + 0.7152 * toLin(g) + 0.0722 * toLin(b);
    }

    function extractDominantAccent(img) {
      try {
        const canvas = document.createElement('canvas');
        canvas.width = 24;
        canvas.height = 24;
        const ctx = canvas.getContext('2d', { willReadFrequently: true });
        ctx.drawImage(img, 0, 0, 24, 24);
        const data = ctx.getImageData(0, 0, 24, 24).data;
        let rSum = 0, gSum = 0, bSum = 0, wSum = 0;
        for (let i = 0; i < data.length; i += 4) {
          const r = data[i], g = data[i + 1], b = data[i + 2];
          const maxC = Math.max(r, g, b), minC = Math.min(r, g, b);
          const lum = (r + g + b) / 3;
          if (lum < 22 || lum > 240) continue;
          const sat = maxC > 0 ? (maxC - minC) / maxC : 0;
          const weight = 0.35 + sat * 2.4;
          rSum += r * weight;
          gSum += g * weight;
          bSum += b * weight;
          wSum += weight;
        }
        if (wSum <= 0.01) return { r: 216, g: 221, b: 232 };
        let r = Math.round(rSum / wSum);
        let g = Math.round(gSum / wSum);
        let b = Math.round(bSum / wSum);
        // Lift very muddy low colors slightly while preserving natural dark vs light polarity
        const maxCh = Math.max(r, g, b);
        if (maxCh > 0 && maxCh < 68) {
          const scale = 68 / maxCh;
          r = Math.min(255, Math.round(r * scale));
          g = Math.min(255, Math.round(g * scale));
          b = Math.min(255, Math.round(b * scale));
        }
        return { r, g, b };
      } catch (_) {
        return { r: 216, g: 221, b: 232 };
      }
    }

    function applyAdaptiveArtworkTheme(thumbUrl) {
      const root = document.documentElement;
      const artA = document.getElementById('bgArtA');
      const artB = document.getElementById('bgArtB');
      if (!thumbUrl) {
        if (artA) artA.classList.remove('visible');
        if (artB) artB.classList.remove('visible');
        lastArtAppliedUrl = '';
        root.style.setProperty('--primary', '#d8dde8');
        root.style.setProperty('--on-primary', '#14171d');
        root.style.setProperty('--primary-container', 'rgba(54, 62, 76, 0.92)');
        root.style.setProperty('--on-primary-container', '#f1f5fb');
        root.style.setProperty('--secondary-container', 'rgba(44, 50, 62, 0.88)');
        root.style.setProperty('--on-secondary-container', '#e8ecf4');
        updatePlayerCoverOverlay();
        return;
      }

      if (lastArtAppliedUrl === thumbUrl) {
        updatePlayerCoverOverlay();
        return;
      }
      lastArtAppliedUrl = thumbUrl;

      const proxied = '/api/thumb?url=' + encodeURIComponent(thumbUrl);
      const loader = new Image();
      loader.crossOrigin = 'anonymous';
      loader.onload = () => {
        if (lastArtAppliedUrl !== thumbUrl) return;
        const incoming = activeBgSlot === 'A' ? artB : artA;
        const outgoing = activeBgSlot === 'A' ? artA : artB;
        if (incoming) {
          incoming.src = proxied;
          requestAnimationFrame(() => {
            incoming.classList.add('visible');
            if (outgoing) outgoing.classList.remove('visible');
            activeBgSlot = activeBgSlot === 'A' ? 'B' : 'A';
          });
        }

        const { r, g, b } = extractDominantAccent(loader);
        const lum = relativeLuminance(r, g, b);
        const onPrimary = lum > 0.34 ? '#101318' : '#f8fafc';

        const sr = Math.min(255, Math.round(r * 0.42 + 28));
        const sg = Math.min(255, Math.round(g * 0.42 + 32));
        const sb = Math.min(255, Math.round(b * 0.42 + 38));
        const sLum = relativeLuminance(sr, sg, sb);
        const onSecondary = sLum > 0.38 ? '#101318' : '#f2f5fa';

        root.style.setProperty('--primary', 'rgb(' + r + ',' + g + ',' + b + ')');
        root.style.setProperty('--on-primary', onPrimary);
        root.style.setProperty('--primary-container', 'rgba(' + sr + ',' + sg + ',' + sb + ', 0.90)');
        root.style.setProperty('--on-primary-container', onSecondary);
        root.style.setProperty('--secondary-container', 'rgba(' + sr + ',' + sg + ',' + sb + ', 0.78)');
        root.style.setProperty('--on-secondary-container', onSecondary);

        if (currentTrack && !currentTrack.isVideo && loader.naturalWidth > 0 && loader.naturalHeight > 0) {
          const ratio = Math.max(0.78, Math.min(1.85, loader.naturalWidth / loader.naturalHeight));
          root.style.setProperty('--player-aspect', ratio.toFixed(3));
        } else {
          root.style.setProperty('--player-aspect', '16 / 9');
        }
        updatePlayerCoverOverlay();
      };
      loader.onerror = () => {
        updatePlayerCoverOverlay();
      };
      loader.src = proxied;
    }

    function updatePlayerCoverOverlay() {
      const coverEl = document.getElementById('playerCoverArt');
      const nativeEl = getNativePlayer();
      const root = document.documentElement;
      if (!coverEl) return;
      if (!currentTrack || !currentTrack.thumbnailUrl) {
        coverEl.classList.add('hidden');
        root.style.setProperty('--player-aspect', '16 / 9');
        return;
      }
      if (currentTrack.isVideo) {
        root.style.setProperty('--player-aspect', '16 / 9');
        // Never show a thumbnail behind video playback; only cover blank audio-only relay fallback if zero video dimensions
        const isNativeVideoFrame = nativeEl && playerEngine === 'native' && nativeEl.videoWidth > 0;
        const shouldHideForVideo = playerEngine === 'yt' || isNativeVideoFrame || (playerEngine === 'native' && nativeEl && nativeEl.readyState === 0);
        coverEl.classList.toggle('hidden', shouldHideForVideo);
        if (!shouldHideForVideo) {
          coverEl.src = '/api/thumb?url=' + encodeURIComponent(currentTrack.thumbnailUrl);
        }
        return;
      }
      // Audio track: always show clean cover art inside player box when native or webaudio relay is active
      const showCover = playerEngine === 'native' || playerEngine === 'webaudio';
      if (showCover) {
        coverEl.src = '/api/thumb?url=' + encodeURIComponent(currentTrack.thumbnailUrl);
        coverEl.classList.remove('hidden');
      } else {
        coverEl.classList.add('hidden');
      }
    }

    function handleYtApiBlocked() {
      ytApiBlocked = true;
      if (pendingVideoId) {
        const vid = pendingVideoId;
        pendingVideoId = null;
        activateNativeRelay(vid);
      }
    }

    function setEngineIndicator(mode, note) {
      const badge = document.getElementById('engineBadge');
      const overlay = document.getElementById('playerOverlayChip');
      if (badge) {
        badge.classList.remove('hidden');
        badge.textContent = mode === 'webaudio' ? 'Host WebAudio Sync' : (mode === 'native' ? 'Host Relay Stream' : 'YouTube Embed');
      }
      if (overlay) {
        if (note) {
          overlay.textContent = note;
          overlay.classList.remove('hidden');
        } else {
          overlay.classList.add('hidden');
        }
      }
    }

    function onYouTubeIframeAPIReady() {
      try {
        ytPlayer = new YT.Player('player', {
          height: '100%',
          width: '100%',
          playerVars: {
            playsinline: 1,
            controls: 0,
            disablekb: 1,
            enablejsapi: 1,
            iv_load_policy: 3,
            modestbranding: 1,
            rel: 0,
            origin: window.location.origin
          },
          events: {
            onReady: () => {
              ytReady = true;
              if (!progressTimer) progressTimer = setInterval(updateSeekUi, 250);
              if (pendingVideoId) {
                const vid = pendingVideoId;
                pendingVideoId = null;
                loadAndPrime(vid);
              }
            },
            onStateChange: handlePlayerStateChange,
            onError: (ev) => {
              const code = ev && ev.data ? ev.data : 0;
              ytOriginErrors += 1;
              if (currentVideoId) {
                if (ytFallbackTriedForVideo === currentVideoId) {
                  const errMsg = lastRelayFailureReason || ('YouTube embed error (' + code + ')');
                  setEngineIndicator('yt', errMsg);
                  if (ws && ws.readyState === 1) ws.send(JSON.stringify({ type: 'DEVICE_ERROR', videoId: currentVideoId }));
                } else {
                  activateNativeRelay(currentVideoId, code);
                }
              }
            }
          }
        });
      } catch (_) {
        ytApiBlocked = true;
      }
    }

    function getNativePlayer() {
      return document.getElementById('nativePlayer');
    }

    function cancelScheduledExecution() {
      activeScheduleSeq += 1;
      if (scheduleWaitId) { clearTimeout(scheduleWaitId); scheduleWaitId = null; }
      if (scheduleRafId) { cancelAnimationFrame(scheduleRafId); scheduleRafId = null; }
      if (driftStartTimeoutId) { clearTimeout(driftStartTimeoutId); driftStartTimeoutId = null; }
      if (driftTimer) { clearInterval(driftTimer); driftTimer = null; }
    }

    function stopWebAudioPlayback(recordOffset) {
      if (webAudioSource) {
        if (recordOffset && webAudioIsPlaying && audioCtx) {
          const elapsed = Math.max(0, audioCtx.currentTime - webAudioStartCtxTime) * webAudioRate;
          webAudioStartOffset = Math.max(0, webAudioStartOffset + elapsed);
        }
        try {
          webAudioSource.onended = null;
          webAudioSource.stop();
          webAudioSource.disconnect();
        } catch (_) {}
        webAudioSource = null;
      }
      webAudioIsPlaying = false;
    }

    function clearWebAudioState() {
      webAudioLoadSeq += 1;
      stopWebAudioPlayback(false);
      if (webAudioFetchCtrl) {
        try { webAudioFetchCtrl.abort(); } catch (_) {}
        webAudioFetchCtrl = null;
      }
      webAudioBuffer = null;
      webAudioVideoId = null;
      webAudioStartOffset = 0;
      webAudioRate = 1.0;
    }

    function getWebAudioCurrentTime() {
      if (!webAudioBuffer) return 0;
      const dur = Number(webAudioBuffer.duration) || 0;
      if (!audioCtx || !webAudioIsPlaying) {
        return Math.min(dur > 0 ? dur : 99999, Math.max(0, webAudioStartOffset));
      }
      const pos = webAudioStartOffset + Math.max(0, audioCtx.currentTime - webAudioStartCtxTime) * webAudioRate;
      return Math.min(dur > 0 ? dur : 99999, Math.max(0, pos));
    }

    function startWebAudioAt(posSeconds, whenAudioCtxTime) {
      if (!audioCtx || !webAudioBuffer) return false;
      if (audioCtx.state === 'suspended') {
        try { audioCtx.resume().catch(() => {}); } catch (_) {}
      }
      stopWebAudioPlayback(false);
      const dur = Number(webAudioBuffer.duration) || 0;
      const safePos = Math.max(0, dur > 0.1 ? Math.min(posSeconds, dur - 0.05) : posSeconds);
      const src = audioCtx.createBufferSource();
      src.buffer = webAudioBuffer;
      src.playbackRate.value = webAudioRate;
      src.connect(audioCtx.destination);
      const startAt = (typeof whenAudioCtxTime === 'number' && whenAudioCtxTime > audioCtx.currentTime)
        ? whenAudioCtxTime
        : audioCtx.currentTime;
      webAudioSource = src;
      webAudioStartCtxTime = startAt;
      webAudioStartOffset = safePos;
      webAudioIsPlaying = true;
      src.onended = () => {
        if (webAudioSource === src) {
          webAudioIsPlaying = false;
          webAudioSource = null;
        }
      };
      src.start(startAt, safePos);
      return true;
    }

    async function activateWebAudioEngine(videoId, primaryUrl, autoCatchupAfterReady) {
      if (!videoId) return;
      clearPrimeTimers();
      clearWebAudioState();
      const AudioContext = window.AudioContext || window.webkitAudioContext;
      if (!AudioContext) {
        setEngineIndicator('native', 'Browser AudioContext unavailable');
        return;
      }
      if (!audioCtx) audioCtx = new AudioContext();
      playerEngine = 'webaudio';
      webAudioVideoId = videoId;
      const mySeq = webAudioLoadSeq;
      const ytEl = document.getElementById('player');
      const nativeEl = getNativePlayer();
      if (ytEl) ytEl.classList.add('hidden');
      if (nativeEl) {
        try { nativeEl.pause(); nativeEl.removeAttribute('src'); nativeEl.removeAttribute('data-vid'); } catch (_) {}
        nativeEl.classList.add('media-inactive');
      }
      updatePlayerCoverOverlay();
      setEngineIndicator('webaudio', 'Buffering Host WebAudio Sync...');
      if (!progressTimer) progressTimer = setInterval(updateSeekUi, 200);

      const baseAudioUrl = '/api/stream?videoId=' + encodeURIComponent(videoId) + '&preferVideo=0' + (canPlayWebmOpus ? '&webm=1' : '');
      const muxedUrl = '/api/stream?videoId=' + encodeURIComponent(videoId) + '&preferVideo=1&fallbackMuxed=1';
      const candidateUrls = primaryUrl
        ? Array.from(new Set([primaryUrl, baseAudioUrl, muxedUrl]))
        : [baseAudioUrl, muxedUrl];

      let lastFailure = 'WebAudio decode failed';
      for (let i = 0; i < candidateUrls.length; i++) {
        if (currentVideoId !== videoId || mySeq !== webAudioLoadSeq || playerEngine !== 'webaudio') return;
        const url = candidateUrls[i];
        try {
          if (webAudioFetchCtrl) { try { webAudioFetchCtrl.abort(); } catch (_) {} }
          webAudioFetchCtrl = new AbortController();
          const resp = await fetch(url, { signal: webAudioFetchCtrl.signal });
          if (!resp.ok) {
            const hdrErr = resp.headers.get('X-Relay-Error');
            let bodyErr = '';
            try { const j = await resp.json(); if (j && j.error) bodyErr = j.error; } catch (_) {}
            lastFailure = 'Host Relay unavailable (' + (bodyErr || hdrErr || ('HTTP ' + resp.status)) + ')';
            continue;
          }
          setEngineIndicator('webaudio', i === 0 ? 'Decoding WebAudio stream...' : 'Decoding MP4 fallback...');
          const buf = await resp.arrayBuffer();
          if (currentVideoId !== videoId || mySeq !== webAudioLoadSeq || playerEngine !== 'webaudio') return;
          const decoded = await audioCtx.decodeAudioData(buf);
          if (currentVideoId !== videoId || mySeq !== webAudioLoadSeq || playerEngine !== 'webaudio') return;
          webAudioBuffer = decoded;
          webAudioStartOffset = 0;
          webAudioRate = 1.0;
          setEngineIndicator('webaudio', '');
          updatePlayerCoverOverlay();

          const dur = Number(decoded.duration) || 0;
          const title = (currentTrack && currentTrack.title) ? currentTrack.title : videoId;
          readySentForVideo = videoId;
          if (ws && ws.readyState === 1) {
            ws.send(JSON.stringify({ type: 'DEVICE_READY', videoId, title, durationSeconds: dur }));
          }
          if (audioCtx.state === 'suspended') {
            try { await audioCtx.resume(); } catch (_) {}
          }
          if (audioCtx.state === 'suspended') {
            pendingPlayAfterUnlock = true;
            setSpeakersLockedUi(true);
            setEngineIndicator('webaudio', 'Tap Unlock Speakers to start audio');
            if (ws && ws.readyState === 1) ws.send(JSON.stringify({ type: 'AUDIO_UNLOCKED', unlocked: false }));
          } else if (autoCatchupAfterReady && currentTrack && currentTrack.isPlaying && ws && ws.readyState === 1) {
            ws.send(JSON.stringify({ type: 'REQUEST_CATCHUP' }));
          }
          return;
        } catch (err) {
          if (err && err.name === 'AbortError') return;
          lastFailure = (err && err.message) ? ('WebAudio error: ' + err.message) : 'Browser audio decode error';
        }
      }
      if (currentVideoId === videoId && mySeq === webAudioLoadSeq) {
        lastRelayFailureReason = lastFailure;
        if (ytReady && !ytApiBlocked && ytOriginErrors === 0 && ytFallbackTriedForVideo !== videoId) {
          tryYouTubeEmbedFallback(videoId);
          return;
        }
        setEngineIndicator('webaudio', lastFailure);
        if (ws && ws.readyState === 1) ws.send(JSON.stringify({ type: 'DEVICE_ERROR', videoId }));
      }
    }

    function tryYouTubeEmbedFallback(videoId) {
      if (!videoId || !ytPlayer || !ytReady) return;
      ytFallbackTriedForVideo = videoId;
      clearPrimeTimers();
      clearWebAudioState();
      playerEngine = 'yt';
      const ytEl = document.getElementById('player');
      const nativeEl = getNativePlayer();
      if (nativeEl) {
        try { nativeEl.pause(); nativeEl.classList.add('media-inactive'); } catch (_) {}
      }
      if (ytEl) ytEl.classList.remove('hidden');
      updatePlayerCoverOverlay();
      setEngineIndicator('yt', 'Trying YouTube Embed fallback...');
      primeState = { videoId, engine: 'yt', briefPlayStarted: false, done: false };
      try {
        ytPlayer.mute();
        ytPlayer.loadVideoById({ videoId, startSeconds: 0 });
      } catch (_) {
        setEngineIndicator('yt', lastRelayFailureReason || 'Playback unavailable');
        if (ws && ws.readyState === 1) ws.send(JSON.stringify({ type: 'DEVICE_ERROR', videoId }));
        return;
      }
      primeTimeout = setTimeout(() => {
        if (primeState && primeState.videoId === videoId && !primeState.done && playerEngine === 'yt') {
          if (primeState.briefPlayStarted) {
            finalizePrime(videoId);
          } else {
            setEngineIndicator('yt', lastRelayFailureReason || 'Playback unavailable');
            if (ws && ws.readyState === 1) ws.send(JSON.stringify({ type: 'DEVICE_ERROR', videoId }));
          }
        }
      }, 2800);
    }

    async function activateNativeRelay(videoId, ytErrorCode, retryCount, useMuxedFallback) {
      if (!videoId) return;
      const attempt = Number(retryCount) || 0;
      if (attempt === 0) {
        nativeMidRecoveryAttempts = 0;
      }
      nativeStallTicks = 0;
      const forceMuxed = !!useMuxedFallback;
      clearPrimeTimers();
      clearWebAudioState();
      if (relayRetryTimer) { clearTimeout(relayRetryTimer); relayRetryTimer = null; }
      playerEngine = 'native';
      const statusMsg = attempt > 0
        ? ('Retrying Host Relay (' + attempt + '/2)...')
        : (ytErrorCode ? 'Switching to Host Relay Stream...' : 'Buffering Host Relay Stream...');
      setEngineIndicator('native', statusMsg);

      try {
        if (ytPlayer && ytReady) {
          ytPlayer.mute();
          ytPlayer.stopVideo && ytPlayer.stopVideo();
        }
      } catch (_) {}

      const ytEl = document.getElementById('player');
      const nativeEl = getNativePlayer();
      if (ytEl) ytEl.classList.add('hidden');
      if (nativeEl) nativeEl.classList.remove('media-inactive');
      updatePlayerCoverOverlay();
      if (!progressTimer) progressTimer = setInterval(updateSeekUi, 200);

      primeState = { videoId, engine: 'native', done: false, retryCount: attempt, forceMuxed };

      // Wait briefly if initial SILENT_WAV_URI gesture unlock is still finishing so we don't abort its play() promise
      if (nativeUnlockPromise) {
        try {
          await Promise.race([nativeUnlockPromise, new Promise((r) => setTimeout(r, 140))]);
        } catch (_) {}
        if (!primeState || primeState.videoId !== videoId || primeState.done || currentVideoId !== videoId || playerEngine !== 'native') {
          return;
        }
      }

      const isVideoTrack = !!(currentTrack && currentTrack.isVideo);
      const preferVideo = (forceMuxed || isVideoTrack) ? '1' : '0';
      const useWebm = !forceMuxed && !isVideoTrack && canPlayWebmOpus;
      const streamUrl = '/api/stream?videoId=' + encodeURIComponent(videoId) +
        '&preferVideo=' + preferVideo +
        (useWebm ? '&webm=1' : '') +
        (forceMuxed ? '&fallbackMuxed=1' : '') +
        (attempt > 0 ? '&refresh=1&retry=' + attempt : '');

      const onCanPlay = () => {
        updatePlayerCoverOverlay();
        if (!primeState || primeState.videoId !== videoId || primeState.done) return;
        finalizeNativePrime(videoId, false);
      };
      const recoverMidPlayback = (label) => {
        if (currentVideoId !== videoId || playerEngine !== 'native') return;
        if (!currentTrack || !currentTrack.isPlaying) return;
        const nowMs = Date.now();
        if ((nowMs - lastNativeRecoveryAt) < 1800) return;
        lastNativeRecoveryAt = nowMs;
        nativeMidRecoveryAttempts += 1;
        if (nativeMidRecoveryAttempts <= 1) {
          setEngineIndicator('native', label || 'Reconnecting Host Relay...');
          nativeEl.removeAttribute('data-vid');
          activateNativeRelay(videoId, 0, 1, !forceMuxed && !isVideoTrack);
          return;
        }
        const hasAudioCtx = !!(window.AudioContext || window.webkitAudioContext);
        if (hasAudioCtx && nativeMidRecoveryAttempts <= 2) {
          activateWebAudioEngine(videoId, null, true);
          return;
        }
        if (nativeMidRecoveryAttempts <= 3) {
          setEngineIndicator('native', 'Reloading stream...');
          nativeEl.removeAttribute('data-vid');
          activateNativeRelay(videoId, 0, 2, true);
        }
      };
      const scheduleRetryOrReport = async () => {
        if (!primeState || primeState.videoId !== videoId || primeState.done) {
          recoverMidPlayback('Relay interrupted — recovering...');
          return;
        }
        if (currentVideoId !== videoId) return;
        const decodeErr = nativeEl && nativeEl.error && nativeEl.error.code === 4;
        if (attempt < 1) {
          const nextAttempt = attempt + 1;
          const nextMuxed = forceMuxed || decodeErr || !isVideoTrack;
          setEngineIndicator('native', nextMuxed ? 'Switching to MP4 fallback...' : ('Relay retry ' + nextAttempt + '/2...'));
          clearPrimeTimers();
          relayRetryTimer = setTimeout(() => {
            if (currentVideoId === videoId && playerEngine === 'native') {
              nativeEl.removeAttribute('data-vid');
              activateNativeRelay(videoId, 0, nextAttempt, nextMuxed);
            }
          }, decodeErr ? 350 : 900);
          return;
        }
        // Native HTML5 media failed on both primary and MP4 fallback: switch audio/blocked streams to WebAudio API decoder
        const hasAudioCtx = !!(window.AudioContext || window.webkitAudioContext);
        if (hasAudioCtx) {
          primeState.done = true;
          clearPrimeTimers();
          activateWebAudioEngine(videoId, streamUrl, !!(currentTrack && currentTrack.isPlaying));
          return;
        }
        let reason = 'YouTube blocked stream on this network';
        try {
          const diag = await fetch(streamUrl, { headers: { 'Range': 'bytes=0-1' } });
          if (!diag.ok) {
            const hdrErr = diag.headers.get('X-Relay-Error');
            let bodyErr = '';
            try {
              const j = await diag.json();
              if (j && j.error) bodyErr = j.error;
            } catch (_) {}
            const detail = bodyErr || hdrErr || ('HTTP ' + diag.status);
            reason = 'Host Relay unavailable (' + detail + ')';
          } else if (nativeEl && nativeEl.error) {
            reason = 'Browser media decode error (' + nativeEl.error.code + ')';
          }
        } catch (_) {}
        setEngineIndicator('native', reason);
        finalizeNativePrime(videoId, true);
      };

      nativeEl.onloadedmetadata = () => updatePlayerCoverOverlay();
      nativeEl.onloadeddata = onCanPlay;
      nativeEl.oncanplay = onCanPlay;
      nativeEl.onplaying = () => {
        nativeStallTicks = 0;
        setEngineIndicator('native', '');
      };
      nativeEl.onwaiting = () => {
        if (currentTrack && currentTrack.isPlaying) setEngineIndicator('native', 'Buffering stream...');
      };
      nativeEl.onstalled = () => {
        if (currentTrack && currentTrack.isPlaying && currentVideoId === videoId) {
          setEngineIndicator('native', 'Buffering stream...');
        }
      };
      nativeEl.onended = () => {
        if (currentVideoId === videoId && currentTrack && currentTrack.isPlaying) {
          const dur = getCurrentPlaybackDuration();
          const cur = getCurrentPlaybackSeconds();
          if (dur > 5 && cur < dur - 3.5) {
            recoverMidPlayback('Stream ended early — recovering...');
          }
        }
      };
      nativeEl.onerror = () => {
        scheduleRetryOrReport();
      };

      nativeEl.playbackRate = 1.0;
      nativeEl.pause();
      nativeEl.muted = false;
      nativeEl.volume = 1.0;
      const loadedVid = nativeEl.getAttribute('data-vid');
      const loadedPref = nativeEl.getAttribute('data-pref');
      if (attempt > 0 || loadedVid !== videoId || loadedPref !== preferVideo || nativeEl.error || nativeEl.networkState === 0) {
        nativeEl.setAttribute('data-vid', videoId);
        nativeEl.setAttribute('data-pref', preferVideo);
        nativeEl.src = streamUrl;
        nativeEl.load();
      } else if (nativeEl.readyState >= 2) {
        finalizeNativePrime(videoId, false);
        return;
      }

      primeTimeout = setTimeout(() => {
        if (!primeState || primeState.videoId !== videoId || primeState.done) return;
        if (nativeEl.readyState >= 1) {
          finalizeNativePrime(videoId, false);
        } else {
          scheduleRetryOrReport();
        }
      }, 22000);
    }

    function finalizeNativePrime(videoId, keepErrorOverlay) {
      if (!primeState || primeState.videoId !== videoId || primeState.done) return;
      primeState.done = true;
      clearPrimeTimers();
      if (relayRetryTimer) { clearTimeout(relayRetryTimer); relayRetryTimer = null; }
      const nativeEl = getNativePlayer();
      if (!keepErrorOverlay) {
        setEngineIndicator('native', '');
      }
      updatePlayerCoverOverlay();
      try {
        nativeEl.playbackRate = 1.0;
        nativeEl.pause();
        if (nativeEl.readyState >= 1 && !(currentTrack && currentTrack.isPlaying)) {
          nativeEl.currentTime = 0;
        }
        nativeEl.muted = false;
        nativeEl.volume = 1.0;
        const dur = (Number.isFinite(nativeEl.duration) && nativeEl.duration > 0) ? nativeEl.duration : 0;
        const title = (currentTrack && currentTrack.title) ? currentTrack.title : videoId;
        if (keepErrorOverlay) {
          if (ws && ws.readyState === 1) {
            ws.send(JSON.stringify({ type: 'DEVICE_ERROR', videoId }));
          }
        } else {
          readySentForVideo = videoId;
          if (ws && ws.readyState === 1) {
            ws.send(JSON.stringify({
              type: 'DEVICE_READY',
              videoId,
              title,
              durationSeconds: dur
            }));
          }
        }
      } catch (_) {
        if (!keepErrorOverlay && ws && ws.readyState === 1) {
          readySentForVideo = videoId;
          ws.send(JSON.stringify({ type: 'DEVICE_READY', videoId, title: videoId, durationSeconds: 0 }));
        }
      }
      primeState = null;
    }

    function getCurrentPlaybackSeconds() {
      if (playerEngine === 'webaudio') {
        if (!currentTrack || webAudioVideoId !== currentTrack.videoId) return 0;
        return getWebAudioCurrentTime();
      }
      if (playerEngine === 'native') {
        const nativeEl = getNativePlayer();
        if (!nativeEl) return 0;
        const vid = nativeEl.getAttribute('data-vid');
        if (!currentTrack || !vid || vid !== currentTrack.videoId) return 0;
        return Number(nativeEl.currentTime) || 0;
      }
      if (ytPlayer && ytReady && ytPlayer.getCurrentTime) {
        if (primeState && !primeState.done) return 0;
        try { return Number(ytPlayer.getCurrentTime()) || 0; } catch (_) {}
      }
      return 0;
    }

    function getCurrentPlaybackDuration() {
      let mediaDur = 0;
      if (playerEngine === 'webaudio') {
        if (currentTrack && webAudioVideoId === currentTrack.videoId && webAudioBuffer && Number.isFinite(webAudioBuffer.duration)) {
          mediaDur = webAudioBuffer.duration;
        }
      } else if (playerEngine === 'native') {
        const nativeEl = getNativePlayer();
        const vid = nativeEl ? nativeEl.getAttribute('data-vid') : null;
        if (nativeEl && currentTrack && vid === currentTrack.videoId && Number.isFinite(nativeEl.duration)) {
          mediaDur = nativeEl.duration;
        }
      } else if (ytPlayer && ytReady && ytPlayer.getDuration) {
        try { mediaDur = Number(ytPlayer.getDuration()) || 0; } catch (_) {}
      }
      return Math.max(mediaDur, currentTrack ? (currentTrack.durationSeconds || 0) : 0);
    }

    function updateSeekUi() {
      if (isScrubbingSeek) return;
      try {
        const cur = currentTrack ? getCurrentPlaybackSeconds() : 0;
        const dur = currentTrack ? getCurrentPlaybackDuration() : 0;
        const slider = document.getElementById('seekSlider');
        if (dur > 1) {
          slider.disabled = false;
          slider.max = String(dur);
          slider.value = String(Math.min(Math.max(cur, 0), dur));
        } else {
          slider.disabled = true;
          slider.max = "1";
          slider.value = "0";
        }
        document.getElementById('timeCurrent').textContent = fmtSec(cur);
        document.getElementById('timeDuration').textContent = fmtSec(dur);
      } catch (_) {}
    }

    document.addEventListener('DOMContentLoaded', () => {
      const slider = document.getElementById('seekSlider');
      slider.addEventListener('input', () => {
        isScrubbingSeek = true;
        document.getElementById('timeCurrent').textContent = fmtSec(slider.value);
      });
      slider.addEventListener('pointercancel', () => { isScrubbingSeek = false; });
      slider.addEventListener('blur', () => { isScrubbingSeek = false; });
      slider.addEventListener('change', () => {
        isScrubbingSeek = false;
        const target = Number(slider.value) || 0;
        const action = (currentTrack && currentTrack.isPlaying) ? 'PLAY' : 'PAUSE';
        if (ws && ws.readyState === 1) {
          ws.send(JSON.stringify({ type: 'REQUEST_SCHEDULE', action, targetPositionSeconds: target }));
        }
      });

      setTimeout(() => {
        if (!ytReady) {
          ytApiBlocked = true;
          if (pendingVideoId) {
            const vid = pendingVideoId;
            pendingVideoId = null;
            activateNativeRelay(vid);
          }
        }
      }, 2800);
    });

    function clearPrimeTimers() {
      if (primeTimeout) { clearTimeout(primeTimeout); primeTimeout = null; }
      if (primePoll) { clearInterval(primePoll); primePoll = null; }
      if (relayRetryTimer) { clearTimeout(relayRetryTimer); relayRetryTimer = null; }
    }

    function finalizePrime(videoId) {
      if (!primeState || primeState.videoId !== videoId || primeState.done) return;
      if (primeState.engine === 'native') {
        finalizeNativePrime(videoId);
        return;
      }
      primeState.done = true;
      clearPrimeTimers();
      setEngineIndicator('yt', '');
      updatePlayerCoverOverlay();
      try {
        ytPlayer.pauseVideo();
        ytPlayer.seekTo(0, true);
        ytPlayer.unMute();
        const data = ytPlayer.getVideoData ? ytPlayer.getVideoData() : {};
        const dur = ytPlayer.getDuration ? ytPlayer.getDuration() : 0;
        if (ws && ws.readyState === 1) {
          ws.send(JSON.stringify({
            type: 'DEVICE_READY',
            videoId,
            title: (data && data.title) ? data.title : videoId,
            durationSeconds: dur || 0
          }));
        }
      } catch (_) {
        if (ws && ws.readyState === 1) {
          ws.send(JSON.stringify({ type: 'DEVICE_READY', videoId, title: videoId, durationSeconds: 0 }));
        }
      }
      primeState = null;
    }

    function handlePlayerStateChange(ev) {
      if (playerEngine !== 'yt' || !primeState || primeState.done) return;
      if (ev.data === YT.PlayerState.PLAYING && !primeState.briefPlayStarted) {
        primeState.briefPlayStarted = true;
        setTimeout(() => {
          if (!primeState || primeState.done || playerEngine !== 'yt') return;
          try {
            ytPlayer.pauseVideo();
            ytPlayer.seekTo(0, true);
            ytPlayer.unMute();
          } catch (_) {}
          primePoll = setInterval(() => {
            if (!primeState || primeState.done || playerEngine !== 'yt') return;
            try {
              const st = ytPlayer.getPlayerState();
              const loaded = ytPlayer.getVideoLoadedFraction ? ytPlayer.getVideoLoadedFraction() : 0;
              if ((st === YT.PlayerState.PAUSED || st === YT.PlayerState.CUED) && loaded > 0.04) {
                finalizePrime(primeState.videoId);
              }
            } catch (_) {}
          }, 80);
          setTimeout(() => {
            if (primeState && !primeState.done && playerEngine === 'yt') finalizePrime(primeState.videoId);
          }, 1100);
        }, 160);
      }
    }

    async function acquireWakeLock() {
      try { if ('wakeLock' in navigator) wakeLock = await navigator.wakeLock.request('screen'); } catch (_) {}
    }

    function setSpeakersLockedUi(locked) {
      speakersUnlocked = !locked;
      document.getElementById('unlockGateCard').classList.toggle('hidden', !locked);
      const pill = document.getElementById('unlockStatusPill');
      if (locked) {
        pill.innerHTML = '<span class="dot-pulse" aria-hidden="true"></span>Speakers Locked';
        pill.className = 'status-pill warn';
      } else {
        pill.innerHTML = '<span class="dot-pulse" aria-hidden="true"></span>Speakers Unlocked';
        pill.className = 'status-pill ready';
      }
    }

    function primeAudioGestureOnly() {
      try {
        const AudioContext = window.AudioContext || window.webkitAudioContext;
        if (!audioCtx && AudioContext) audioCtx = new AudioContext();
        if (audioCtx && audioCtx.state === 'suspended') {
          audioCtx.resume().catch(() => {});
        }
        if (audioCtx) {
          const osc = audioCtx.createOscillator();
          const gain = audioCtx.createGain();
          gain.gain.value = 0.0001;
          osc.connect(gain); gain.connect(audioCtx.destination);
          osc.start(); osc.stop(audioCtx.currentTime + 0.05);
        }
      } catch (_) {}
      const nativeEl = getNativePlayer();
      if (nativeEl) {
        nativeEl.muted = false;
        nativeEl.volume = 1.0;
        const hasRealVideo = !!nativeEl.getAttribute('data-vid');
        if (!nativeGestureUnlocked && !hasRealVideo && !nativeUnlockPromise) {
          try {
            nativeEl.src = SILENT_WAV_URI;
            const gp = nativeEl.play();
            nativeGestureUnlocked = true;
            if (gp && typeof gp.then === 'function') {
              nativeUnlockPromise = gp.then(() => {
                nativeUnlockPromise = null;
                if (!nativeEl.getAttribute('data-vid') && playerEngine !== 'webaudio') {
                  try { nativeEl.pause(); } catch (_) {}
                }
              }).catch((err) => {
                nativeUnlockPromise = null;
                // Replacing src during LOAD_TRACK cancels SILENT_WAV_URI with AbortError; keep gesture unlocked
                if (err && err.name === 'AbortError') return;
                if (audioCtx && audioCtx.state === 'running') return;
                nativeGestureUnlocked = false;
                setSpeakersLockedUi(true);
                if (ws && ws.readyState === 1) {
                  ws.send(JSON.stringify({ type: 'AUDIO_UNLOCKED', unlocked: false }));
                }
              });
            }
          } catch (_) {
            nativeGestureUnlocked = false;
          }
        }
      }
      setSpeakersLockedUi(false);
    }

    function unlockSpeakers() {
      primeAudioGestureOnly();
      if (ws && ws.readyState === 1) ws.send(JSON.stringify({ type: 'AUDIO_UNLOCKED', unlocked: true }));
      const nativeEl = getNativePlayer();
      if (playerEngine === 'webaudio') {
        pendingPlayAfterUnlock = false;
        if (ws && ws.readyState === 1 && readySentForVideo === currentVideoId) {
          ws.send(JSON.stringify({ type: 'REQUEST_CATCHUP' }));
        } else if (currentVideoId) {
          loadAndPrime(currentVideoId);
        }
      } else if (playerEngine === 'native' && nativeEl && nativeEl.getAttribute('data-vid') === currentVideoId && nativeEl.readyState >= 1) {
        nativeEl.muted = false;
        nativeEl.volume = 1.0;
        pendingPlayAfterUnlock = false;
        if (currentTrack && currentTrack.isPlaying) {
          if (latestHostSync && latestHostSync.videoId === currentVideoId) {
            try {
              const exp = latestHostSync.positionSeconds + Math.max(0, (syncedNow() - manualOffsetMs - latestHostSync.measuredAtServerMs) / 1000);
              if (Number.isFinite(exp) && exp >= 0) nativeEl.currentTime = exp;
            } catch (_) {}
          }
          nativeEl.play().catch(() => {});
        }
        if (ws && ws.readyState === 1 && readySentForVideo === currentVideoId) {
          ws.send(JSON.stringify({ type: 'REQUEST_CATCHUP' }));
        }
      } else if (playerEngine === 'yt' && ytPlayer && ytReady && !primeState) {
        try {
          ytPlayer.unMute();
          if (currentTrack && currentTrack.isPlaying) ytPlayer.playVideo();
        } catch (_) {}
        if (ws && ws.readyState === 1) ws.send(JSON.stringify({ type: 'REQUEST_CATCHUP' }));
      } else if (currentVideoId) {
        loadAndPrime(currentVideoId);
      }
    }

    function joinRoom(isAutoReconnect) {
      // Reveal room container synchronously so #nativePlayer isn't inside display:none during gesture unlock
      if (!isAutoReconnect) {
        document.body.classList.add('in-room');
        document.getElementById('joinCard').classList.add('hidden');
        document.getElementById('roomArea').classList.remove('hidden');
        primeAudioGestureOnly();
      }
      const name = (document.getElementById('nameInput').value || 'Web Device').trim();
      const wsUrl = 'ws://' + window.location.hostname + ':' + WS_PORT;
      ws = new WebSocket(wsUrl);
      ws.onopen = () => {
        document.body.classList.add('in-room');
        document.getElementById('joinCard').classList.add('hidden');
        document.getElementById('roomArea').classList.remove('hidden');
        acquireWakeLock();
        ws.send(JSON.stringify({ type: 'JOIN_ROOM', clientId, displayName: name, role: 'GUEST', roomCode: ROOM_CODE, isAudioUnlocked: speakersUnlocked }));
        runNtpBurst();
        if (ntpInterval) clearInterval(ntpInterval);
        ntpInterval = setInterval(runNtpBurst, 12000);
      };
      ws.onmessage = (ev) => handleMsg(JSON.parse(ev.data));
      ws.onclose = () => {
        setTimeout(() => { if (!ws || ws.readyState > 1) joinRoom(true); }, 2500);
      };
    }

    function runNtpBurst() {
      if (!ws || ws.readyState !== 1) return;
      ntpSamples = [];
      for (let i = 0; i < 6; i++) {
        setTimeout(() => {
          if (ws && ws.readyState === 1) {
            ws.send(JSON.stringify({ type: 'PING', pingId: String(i), clientSendTime: Date.now() }));
          }
        }, i * 35);
      }
    }

    function handleMsg(msg) {
      if (msg.type === 'PONG') {
        const t4 = Date.now();
        const rtt = (t4 - msg.clientSendTime) - (msg.serverSendTime - msg.serverReceiveTime);
        const offset = ((msg.serverReceiveTime - msg.clientSendTime) + (msg.serverSendTime - t4)) / 2;
        ntpSamples.push({ rtt: Math.max(0, rtt), offset });
        if (ntpSamples.length >= 4) {
          ntpSamples.sort((a, b) => a.rtt - b.rtt);
          clockOffsetMs = Math.round(ntpSamples[0].offset);
          const bestRtt = Math.round(ntpSamples[0].rtt);
          document.getElementById('offsetLabel').textContent = (clockOffsetMs >= 0 ? '+' : '') + clockOffsetMs + 'ms';
          document.getElementById('rttLabel').textContent = bestRtt + 'ms';
          ws.send(JSON.stringify({ type: 'SYNC_STATUS', clockOffsetMs, rttMs: bestRtt }));
        }
      } else if (msg.type === 'LOAD_TRACK') {
        const sameTrackPlaying =
          currentVideoId === msg.videoId &&
          currentTrack &&
          currentTrack.isPlaying &&
          !primeState &&
          readySentForVideo === msg.videoId;
        currentTrack = {
          ...(currentTrack || {}),
          videoId: msg.videoId,
          title: msg.title || msg.videoId,
          artist: msg.artist || '',
          thumbnailUrl: msg.thumbnailUrl || '',
          submittedBy: msg.submittedBy || '',
          isVideo: !!msg.isVideo
        };
        applyAdaptiveArtworkTheme(msg.thumbnailUrl || ('https://i.ytimg.com/vi/' + msg.videoId + '/hqdefault.jpg'));
        if (sameTrackPlaying) {
          if (ws && ws.readyState === 1) ws.send(JSON.stringify({ type: 'REQUEST_CATCHUP' }));
          return;
        }
        currentVideoId = msg.videoId;
        cancelScheduledExecution();
        clearWebAudioState();
        latestHostSync = null;
        pendingPlayAfterUnlock = false;
        readySentForVideo = null;
        ytFallbackTriedForVideo = null;
        lastRelayFailureReason = '';
        nativeMidRecoveryAttempts = 0;
        nativeStallTicks = 0;
        const nativeEl = getNativePlayer();
        if (nativeEl) {
          try {
            nativeEl.playbackRate = 1.0;
            nativeEl.pause();
          } catch (_) {}
        }
        loadAndPrime(msg.videoId);
      } else if (msg.type === 'ROOM_STATE') {
        renderRoom(msg);
      } else if (msg.type === 'SCHEDULE_ACTION') {
        scheduleCommand(msg);
      } else if (msg.type === 'HOST_PLAYBACK_SYNC') {
        if (currentTrack && msg.videoId === currentTrack.videoId) {
          latestHostSync = {
            videoId: msg.videoId,
            positionSeconds: Number(msg.positionSeconds) || 0,
            measuredAtServerMs: Number(msg.measuredAtServerMs) || syncedNow(),
            playerState: Number(msg.playerState),
            receivedAtMs: Date.now()
          };
        }
      }
    }

    function swipeRowClass(idx, len) {
      if (len <= 1) return 'swipe-row only';
      if (idx === 0) return 'swipe-row first';
      if (idx === len - 1) return 'swipe-row last';
      return 'swipe-row';
    }

    function attachSwipeRight(rowEl, isDanger, onTrigger) {
      const fg = rowEl.querySelector('.seg-item');
      const bg = rowEl.querySelector('.swipe-bg');
      const pill = rowEl.querySelector('.swipe-pill-label');
      if (!fg || !bg) return;

      let startX = 0, startY = 0, locked = false, rejected = false, activePointer = null;
      const maxPull = 116;
      const armPull = 48;

      fg.addEventListener('pointerdown', (e) => {
        if (e.button !== 0 && e.pointerType === 'mouse') return;
        if (e.target && e.target.closest('button, a, input')) return;
        activePointer = e.pointerId;
        startX = e.clientX;
        startY = e.clientY;
        locked = false;
        rejected = false;
        try { fg.setPointerCapture(e.pointerId); } catch (_) {}
      });

      fg.addEventListener('pointermove', (e) => {
        if (e.pointerId !== activePointer || rejected) return;
        const dx = e.clientX - startX;
        const dy = e.clientY - startY;
        if (!locked) {
          if (Math.abs(dy) > 10 && Math.abs(dy) > Math.abs(dx)) {
            rejected = true;
            return;
          }
          if (dx > 8 && dx > Math.abs(dy) * 1.1) {
            locked = true;
            fg.classList.add('dragging');
          }
        }
        if (locked) {
          e.preventDefault();
          const pos = Math.max(0, dx);
          const elastic = maxPull * Math.tanh(pos / (maxPull * 0.85));
          fg.style.transform = 'translate3d(' + elastic.toFixed(1) + 'px, 0, 0)';
          bg.style.opacity = Math.min(1, elastic / 24).toFixed(2);
          const armed = elastic >= armPull;
          bg.classList.toggle('armed', armed);
          if (pill) {
            pill.textContent = armed ? (isDanger ? 'Release to remove' : 'Release to queue') : (isDanger ? 'Swipe right to remove' : 'Swipe right to queue');
          }
        }
      });

      const finish = (e) => {
        if (e.pointerId !== activePointer) return;
        activePointer = null;
        if (!locked) return;
        const dx = Math.max(0, e.clientX - startX);
        const elastic = maxPull * Math.tanh(dx / (maxPull * 0.85));
        const armed = elastic >= armPull;
        fg.classList.remove('dragging');
        fg.style.transform = 'translate3d(0, 0, 0)';
        bg.style.opacity = '0';
        bg.classList.remove('armed');
        if (armed) onTrigger();
      };
      fg.addEventListener('pointerup', finish);
      fg.addEventListener('pointercancel', finish);
    }

    function renderRoom(state) {
      const count = state.members.length;
      document.getElementById('deviceCountPill').textContent = count + (count === 1 ? ' Device' : ' Devices');
      document.getElementById('delayLabel').textContent = Number(state.delaySeconds).toFixed(1) + 's';
      currentTrack = state.currentTrack || null;
      if (currentTrack) {
        document.getElementById('trackTitle').textContent = currentTrack.title || currentTrack.videoId;
        const subParts = [];
        if (currentTrack.artist) subParts.push(currentTrack.artist);
        if (currentTrack.submittedBy) subParts.push('Added by ' + currentTrack.submittedBy);
        document.getElementById('trackSub').textContent = subParts.join(' · ') || 'Synced playback';
        document.getElementById('playBtn').disabled = false;
        document.getElementById('pauseBtn').disabled = false;
        applyAdaptiveArtworkTheme(currentTrack.thumbnailUrl || ('https://i.ytimg.com/vi/' + currentTrack.videoId + '/hqdefault.jpg'));
        if (currentVideoId !== currentTrack.videoId) {
          currentVideoId = currentTrack.videoId;
          loadAndPrime(currentVideoId);
        }
      } else {
        currentVideoId = null;
        cancelScheduledExecution();
        clearWebAudioState();
        const nativeEl = getNativePlayer();
        if (nativeEl) {
          try { nativeEl.playbackRate = 1.0; nativeEl.pause(); } catch (_) {}
        }
        document.getElementById('trackTitle').textContent = 'Ready for YouTube or YT Music';
        document.getElementById('trackSub').textContent = 'Search YT Music or paste a link in the panel';
        document.getElementById('playBtn').disabled = true;
        document.getElementById('pauseBtn').disabled = true;
        applyAdaptiveArtworkTheme('');
      }

      const q = state.queue || [];
      document.getElementById('tabBtnQueue').textContent = 'Queue (' + q.length + ')';
      document.getElementById('clearQueueBtn').classList.toggle('hidden', q.length === 0);
      const qList = document.getElementById('queueList');
      if (q.length === 0) {
        const sug = state.autoplayEnabled ? state.autoplaySuggestion : null;
        if (sug) {
          document.getElementById('queueSubLabel').textContent = 'Up Next Autoplay ready';
          qList.innerHTML =
            '<div class="status-msg" style="margin-bottom:8px;">AUTOPLAY UP NEXT · ' + esc(sug.addedBy || 'Room Creator') + '</div>' +
            '<div class="segmented-list">' +
              '<div class="swipe-row only">' +
                '<div class="seg-item">' +
                  '<img class="thumb" src="' + esc(sug.thumbnailUrl) + '" alt="" />' +
                  '<div class="item-meta"><div class="item-title">' + esc(sug.title) + '</div><div class="item-sub">' + esc(sug.artist || 'YouTube Autoplay') + '</div></div>' +
                  '<button class="btn btn-primary btn-sm" onclick="sendNext()">Play</button>' +
                '</div>' +
              '</div>' +
            '</div>';
        } else {
          document.getElementById('queueSubLabel').textContent = 'Shared room playback order';
          qList.innerHTML = '<div class="empty-state">Queue is empty. Search YT Music to add songs.</div>';
        }
      } else {
        document.getElementById('queueSubLabel').textContent = q.length + (q.length === 1 ? ' track queued · Swipe right to remove' : ' tracks queued · Swipe right to remove');
        qList.innerHTML = '<div class="segmented-list">' + q.map((item, idx) =>
          '<div class="' + swipeRowClass(idx, q.length) + '" data-qid="' + esc(item.queueItemId) + '">' +
            '<div class="swipe-bg danger">' +
              '<span class="swipe-pill"><span class="swipe-pill-label">Swipe right to remove</span></span>' +
            '</div>' +
            '<div class="seg-item">' +
              '<img class="thumb" src="' + esc(item.thumbnailUrl) + '" alt="" />' +
              '<div class="item-meta">' +
                '<div class="item-title">' + esc(item.title) + '</div>' +
                '<div class="item-sub">' + esc((item.artist ? item.artist + ' · ' : '') + 'By ' + (item.addedBy || 'Member')) + '</div>' +
              '</div>' +
              '<button class="btn btn-tonal btn-sm" onclick="playQueueItem(\'' + esc(item.queueItemId) + '\')">Play</button>' +
              '<button class="btn btn-danger btn-sm icon-btn" onclick="removeQueueItem(\'' + esc(item.queueItemId) + '\')" aria-label="Remove track">' +
                '<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round"><path d="M18 6L6 18M6 6l12 12"/></svg>' +
              '</button>' +
            '</div>' +
          '</div>'
        ).join('') + '</div>';
        qList.querySelectorAll('.swipe-row[data-qid]').forEach((row) => {
          const qid = row.getAttribute('data-qid');
          attachSwipeRight(row, true, () => removeQueueItem(qid));
        });
      }

      const list = document.getElementById('rosterList');
      list.innerHTML = '<div class="segmented-list">' + state.members.map((m, idx) => {
        const ready = m.readiness === 'READY';
        const err = m.readiness === 'ERROR';
        const rClass = ready ? 'ready' : (err ? 'error' : 'wait');
        const rText = ready ? 'Ready' : (m.readiness === 'LOCKED' ? 'Locked' : (err ? 'Error' : 'Buffering'));
        return '<div class="' + swipeRowClass(idx, state.members.length) + '">' +
          '<div class="seg-item">' +
            '<div class="item-meta">' +
              '<div class="item-title">' + esc(m.displayName) +
                '<span class="role-badge ' + (m.role === 'HOST' ? 'host' : '') + '">' + esc(m.role) + '</span>' +
              '</div>' +
              '<div class="item-sub mono">Offset ' + (m.clockOffsetMs >= 0 ? '+' : '') + m.clockOffsetMs + 'ms · RTT ' + (m.rttMs || 0) + 'ms</div>' +
            '</div>' +
            '<span class="readiness-pill ' + rClass + '">' + rText + '</span>' +
          '</div>' +
        '</div>';
      }).join('') + '</div>';
    }

    function loadAndPrime(videoId) {
      if (!videoId) return;
      clearPrimeTimers();

      const isHttpLan = window.location.protocol === 'http:';
      if (isHttpLan || ytApiBlocked || ytOriginErrors >= 1) {
        activateNativeRelay(videoId);
        return;
      }
      if (!ytReady || !ytPlayer) {
        pendingVideoId = videoId;
        return;
      }

      playerEngine = 'yt';
      clearWebAudioState();
      setEngineIndicator('yt', '');
      const ytEl = document.getElementById('player');
      const nativeEl = getNativePlayer();
      if (nativeEl) {
        nativeEl.playbackRate = 1.0;
        nativeEl.pause();
        nativeEl.classList.add('media-inactive');
      }
      if (ytEl) ytEl.classList.remove('hidden');
      updatePlayerCoverOverlay();

      primeState = { videoId, engine: 'yt', briefPlayStarted: false, done: false };
      try {
        ytPlayer.mute();
        ytPlayer.loadVideoById({ videoId, startSeconds: 0 });
      } catch (_) {
        activateNativeRelay(videoId);
        return;
      }
      primeTimeout = setTimeout(() => {
        if (primeState && primeState.videoId === videoId && !primeState.done && playerEngine === 'yt') {
          if (primeState.briefPlayStarted) {
            finalizePrime(videoId);
          } else {
            ytOriginErrors += 1;
            activateNativeRelay(videoId);
          }
        }
      }, 1500);
    }

    function scheduleCommand(cmd) {
      cancelScheduledExecution();
      const mySeq = activeScheduleSeq;
      activeSchedule = cmd;
      const effectiveTarget = cmd.targetExecutionTime + manualOffsetMs;
      const totalLead = Math.max(effectiveTarget - syncedNow(), 1);
      const banner = document.getElementById('scheduleBanner');
      const fill = document.getElementById('scheduleProgressFill');
      banner.style.display = 'block';
      document.getElementById('scheduleTitle').textContent = 'Scheduled ' + cmd.action;
      document.getElementById('scheduleWallTime').textContent =
        'Target ' + fmtSec(cmd.targetPositionSeconds) + ' · Clock ' + new Date(cmd.targetExecutionTime).toLocaleTimeString();

      let preSeekDone = false;
      function executeFire() {
        if (mySeq !== activeScheduleSeq) return;
        if (currentTrack && cmd.videoId && currentTrack.videoId !== cmd.videoId) return;
        document.getElementById('scheduleCountdown').textContent = '0.00s';
        if (fill) fill.style.width = '100%';

        if (playerEngine === 'webaudio') {
          if (cmd.action === 'PLAY') {
            if (!webAudioBuffer || webAudioVideoId !== cmd.videoId) {
              activateWebAudioEngine(cmd.videoId, null, true);
            } else if (audioCtx && audioCtx.state === 'suspended') {
              audioCtx.resume().then(() => {
                if (mySeq !== activeScheduleSeq) return;
                webAudioRate = 1.0;
                startWebAudioAt(cmd.targetPositionSeconds, audioCtx.currentTime);
                startDriftCheck(cmd, mySeq);
              }).catch(() => {
                pendingPlayAfterUnlock = true;
                setSpeakersLockedUi(true);
                setEngineIndicator('webaudio', 'Tap Unlock Speakers to start audio');
                if (ws && ws.readyState === 1) ws.send(JSON.stringify({ type: 'AUDIO_UNLOCKED', unlocked: false }));
              });
            } else {
              webAudioRate = 1.0;
              startWebAudioAt(cmd.targetPositionSeconds, audioCtx ? audioCtx.currentTime : undefined);
              startDriftCheck(cmd, mySeq);
            }
          } else {
            stopWebAudioPlayback(false);
            webAudioStartOffset = Math.max(0, cmd.targetPositionSeconds);
          }
        } else if (playerEngine === 'native') {
          const nativeEl = getNativePlayer();
          if (nativeEl) {
            try {
              const cur = Number(nativeEl.currentTime) || 0;
              if (cmd.action === 'PLAY') {
                pendingPlayAfterUnlock = false;
                if (nativeEl.readyState >= 1 && Math.abs(cur - cmd.targetPositionSeconds) > 0.25) {
                  nativeEl.currentTime = cmd.targetPositionSeconds;
                }
                nativeEl.playbackRate = 1.0;
                nativeEl.muted = false;
                nativeEl.volume = 1.0;
                const p = nativeEl.play();
                if (p && typeof p.catch === 'function') {
                  p.catch((err) => {
                    try { nativeEl.pause(); } catch (_) {}
                    const isNotAllowed = err && err.name === 'NotAllowedError';
                    const canFallbackWebAudio = !!(window.AudioContext || window.webkitAudioContext) &&
                      (!isNotAllowed || (audioCtx && audioCtx.state === 'running'));
                    if (canFallbackWebAudio) {
                      activateWebAudioEngine(cmd.videoId, nativeEl.src || null, true);
                      return;
                    }
                    // Never play silently muted (which makes the playhead move with no audio)
                    pendingPlayAfterUnlock = true;
                    setSpeakersLockedUi(true);
                    setEngineIndicator('native', 'Tap Unlock Speakers to start audio');
                    if (ws && ws.readyState === 1) {
                      ws.send(JSON.stringify({ type: 'AUDIO_UNLOCKED', unlocked: false }));
                    }
                  });
                }
                startDriftCheck(cmd, mySeq);
              } else {
                pendingPlayAfterUnlock = false;
                nativeEl.playbackRate = 1.0;
                nativeEl.pause();
                if (nativeEl.readyState >= 1 && Math.abs(cur - cmd.targetPositionSeconds) > 0.22) {
                  nativeEl.currentTime = cmd.targetPositionSeconds;
                }
              }
            } catch (_) {}
          }
        } else if (ytPlayer && ytReady) {
          try {
            const st = ytPlayer.getPlayerState ? ytPlayer.getPlayerState() : -1;
            const cur = ytPlayer.getCurrentTime ? ytPlayer.getCurrentTime() : 0;
            const recentlyPreSeeked = (Date.now() - lastPreSeekAt) < 2500 && Math.abs(lastPreSeekPos - cmd.targetPositionSeconds) < 0.35;
            if (cmd.action === 'PLAY') {
              if (Math.abs(cur - cmd.targetPositionSeconds) > 0.32 && (!recentlyPreSeeked || st === YT.PlayerState.UNSTARTED)) {
                ytPlayer.seekTo(cmd.targetPositionSeconds, true);
              }
              ytPlayer.unMute();
              ytPlayer.playVideo();
              startDriftCheck(cmd, mySeq);
            } else {
              ytPlayer.pauseVideo();
              if (Math.abs(cur - cmd.targetPositionSeconds) > 0.35) {
                ytPlayer.seekTo(cmd.targetPositionSeconds, true);
              }
            }
          } catch (_) {}
        }
        setTimeout(() => {
          if (mySeq === activeScheduleSeq) banner.style.display = 'none';
        }, 900);
      }

      function tick() {
        if (mySeq !== activeScheduleSeq) return;
        const remaining = effectiveTarget - syncedNow();
        if (fill) {
          const pct = Math.max(0, Math.min(100, (1 - (remaining / totalLead)) * 100));
          fill.style.width = pct.toFixed(1) + '%';
        }
        if (remaining <= 1200 && !preSeekDone && cmd.action === 'PLAY') {
          preSeekDone = true;
          lastPreSeekPos = cmd.targetPositionSeconds;
          lastPreSeekAt = Date.now();
          if (playerEngine === 'native') {
            const nativeEl = getNativePlayer();
            if (nativeEl && nativeEl.readyState >= 1 && Math.abs((nativeEl.currentTime || 0) - cmd.targetPositionSeconds) > 0.20) {
              try { nativeEl.currentTime = cmd.targetPositionSeconds; } catch (_) {}
            }
          } else if (ytPlayer && ytReady) {
            try {
              const st = ytPlayer.getPlayerState ? ytPlayer.getPlayerState() : -1;
              const cur = ytPlayer.getCurrentTime ? ytPlayer.getCurrentTime() : 0;
              if (!((st === YT.PlayerState.PAUSED || st === YT.PlayerState.CUED) && Math.abs(cur - cmd.targetPositionSeconds) < 0.28)) {
                ytPlayer.seekTo(cmd.targetPositionSeconds, true);
              }
            } catch (_) {}
          }
        }
        if (remaining <= 16) {
          if (remaining > 0) {
            const deadline = performance.now() + remaining;
            while (performance.now() < deadline) {}
          }
          executeFire();
          return;
        }
        document.getElementById('scheduleCountdown').textContent = '-' + (remaining / 1000).toFixed(2) + 's';
        if (remaining > 45) {
          scheduleWaitId = setTimeout(() => {
            if (mySeq === activeScheduleSeq) scheduleRafId = requestAnimationFrame(tick);
          }, Math.min(remaining - 28, 35));
        } else {
          scheduleRafId = requestAnimationFrame(tick);
        }
      }
      scheduleRafId = requestAnimationFrame(tick);
    }

    function computeExpectedHostPosition(cmd) {
      if (latestHostSync &&
          latestHostSync.videoId === cmd.videoId &&
          latestHostSync.playerState === 1 &&
          (Date.now() - latestHostSync.receivedAtMs) < 8000) {
        return latestHostSync.positionSeconds + ((syncedNow() - manualOffsetMs - latestHostSync.measuredAtServerMs) / 1000);
      }
      return cmd.targetPositionSeconds + ((syncedNow() - manualOffsetMs - cmd.targetExecutionTime) / 1000);
    }

    function startDriftCheck(cmd, mySeq) {
      if (driftStartTimeoutId) { clearTimeout(driftStartTimeoutId); driftStartTimeoutId = null; }
      if (driftTimer) { clearInterval(driftTimer); driftTimer = null; }
      nativeStallTicks = 0;
      driftStartTimeoutId = setTimeout(() => {
        if (mySeq !== activeScheduleSeq) return;
        const check = () => {
          if (mySeq !== activeScheduleSeq || !currentTrack || currentTrack.videoId !== cmd.videoId || !currentTrack.isPlaying) {
            if (driftTimer) { clearInterval(driftTimer); driftTimer = null; }
            return;
          }
          const expected = computeExpectedHostPosition(cmd);
          if (expected < 0) return;

          if (playerEngine === 'webaudio') {
            if (!webAudioBuffer || !audioCtx || !webAudioIsPlaying) return;
            const measured = getWebAudioCurrentTime();
            const diff = expected - measured;
            if (Math.abs(diff) > 0.35) {
              webAudioRate = 1.0;
              startWebAudioAt(expected + 0.03, audioCtx.currentTime);
            } else if (Math.abs(diff) > 0.030) {
              webAudioRate = Number(Math.max(0.94, Math.min(1.06, 1.0 + diff * 0.45)).toFixed(3));
              if (webAudioSource) webAudioSource.playbackRate.value = webAudioRate;
            } else if (webAudioRate !== 1.0) {
              webAudioRate = 1.0;
              if (webAudioSource) webAudioSource.playbackRate.value = 1.0;
            }
          } else if (playerEngine === 'native') {
            const nativeEl = getNativePlayer();
            if (!nativeEl) return;
            const dur = getCurrentPlaybackDuration();
            if (nativeEl.ended && dur > 5 && expected < dur - 3.5) {
              if (typeof nativeEl.onended === 'function') nativeEl.onended();
              return;
            }
            if (nativeEl.readyState < 2) {
              nativeStallTicks += 1;
              if (nativeStallTicks >= 5 && (Date.now() - lastNativeRecoveryAt) >= 4000) {
                nativeStallTicks = 0;
                if (typeof nativeEl.onerror === 'function') nativeEl.onerror();
              }
              return;
            }
            nativeStallTicks = 0;
            if (nativeEl.paused) {
              if (!pendingPlayAfterUnlock && speakersUnlocked) {
                try {
                  if (Math.abs((nativeEl.currentTime || 0) - expected) > 0.35) {
                    nativeEl.currentTime = expected + 0.04;
                  }
                  const rp = nativeEl.play();
                  if (rp && typeof rp.catch === 'function') {
                    rp.catch(() => {});
                  }
                } catch (_) {}
              }
              return;
            }
            const measured = Number(nativeEl.currentTime) || 0;
            const diff = expected - measured; // positive = web is behind host
            if (Math.abs(diff) > 0.85) {
              try {
                nativeEl.playbackRate = 1.0;
                nativeEl.currentTime = expected + 0.06;
              } catch (_) {}
            } else if (Math.abs(diff) > 0.045) {
              const rate = Math.max(0.90, Math.min(1.12, 1.0 + diff * 0.45));
              nativeEl.playbackRate = Number(rate.toFixed(3));
            } else if (nativeEl.playbackRate !== 1.0) {
              nativeEl.playbackRate = 1.0;
            }
          } else if (ytPlayer && ytReady) {
            try {
              const st = ytPlayer.getPlayerState ? ytPlayer.getPlayerState() : -1;
              if (st !== YT.PlayerState.PLAYING) return;
              const measured = ytPlayer.getCurrentTime ? ytPlayer.getCurrentTime() : 0;
              if (Math.abs(measured - expected) > 0.55) {
                ytPlayer.seekTo(expected + 0.12, true);
              }
            } catch (_) {}
          }
        };
        check();
        driftTimer = setInterval(check, 1100);
      }, 1100);
    }

    function switchTab(name) {
      document.getElementById('tabQueue').classList.toggle('hidden', name !== 'queue');
      document.getElementById('tabSearch').classList.toggle('hidden', name !== 'search');
      document.getElementById('tabSync').classList.toggle('hidden', name !== 'sync');
      document.getElementById('tabBtnQueue').classList.toggle('active', name === 'queue');
      document.getElementById('tabBtnSearch').classList.toggle('active', name === 'search');
      document.getElementById('tabBtnSync').classList.toggle('active', name === 'sync');
    }

    function setFilter(filter, btn) {
      currentSearchFilter = filter;
      document.querySelectorAll('#filterRow .chip').forEach(c => c.classList.remove('active'));
      if (btn) btn.classList.add('active');
      if (document.getElementById('searchInput').value.trim()) runSearchOrResolve();
    }

    async function runSearchOrResolve() {
      const val = document.getElementById('searchInput').value.trim();
      if (!val) return;
      const status = document.getElementById('searchStatus');
      const box = document.getElementById('searchResults');
      const isUrl = /youtube\.com|youtu\.be/i.test(val) || /^[a-zA-Z0-9_-]{11}$/.test(val);
      status.textContent = isUrl ? 'Resolving link...' : 'Searching YT Music...';
      try {
        if (isUrl) {
          const resp = await fetch('/api/resolve?url=' + encodeURIComponent(val));
          const data = await resp.json();
          if (data.tracks && data.tracks.length > 0 && ws && ws.readyState === 1) {
            const addedBy = document.getElementById('nameInput').value.trim() || 'Web Device';
            ws.send(JSON.stringify({
              type: 'ENQUEUE_TRACKS',
              playIfIdle: true,
              items: data.tracks.map(t => ({
                videoId: t.videoId,
                title: t.title,
                artist: t.artist,
                durationSeconds: t.durationSeconds || 0,
                thumbnailUrl: t.thumbnailUrl || '',
                addedBy,
                isVideo: !!t.isVideo
              }))
            }));
            document.getElementById('searchInput').value = '';
            status.textContent = 'Added ' + data.tracks.length + (data.tracks.length === 1 ? ' track' : ' tracks') + ' to room!';
            switchTab('queue');
          } else {
            status.textContent = data.error || 'Could not resolve that YouTube link.';
          }
          return;
        }
        const resp = await fetch('/api/search?q=' + encodeURIComponent(val) + '&filter=' + encodeURIComponent(currentSearchFilter));
        const data = await resp.json();
        lastSearchResults = data.results || [];
        status.textContent = lastSearchResults.length ? '' : (data.error || 'No results found');
        box.innerHTML = '<div class="segmented-list">' + lastSearchResults.map((r, idx) =>
          '<div class="' + swipeRowClass(idx, lastSearchResults.length) + '" data-sidx="' + idx + '">' +
            '<div class="swipe-bg add">' +
              '<span class="swipe-pill"><span class="swipe-pill-label">Swipe right to queue</span></span>' +
            '</div>' +
            '<div class="seg-item">' +
              '<img class="thumb" src="' + esc(r.thumbnailUrl) + '" alt="" />' +
              '<div class="item-meta">' +
                '<div class="item-title">' + esc(r.title) + '</div>' +
                '<div class="item-sub">' + esc(r.type + (r.subtitle ? ' · ' + r.subtitle : '')) + '</div>' +
              '</div>' +
              '<button class="btn btn-tonal btn-sm" onclick="addSearchIdx(' + idx + ', false)">+ Queue</button>' +
              '<button class="btn btn-primary btn-sm" onclick="addSearchIdx(' + idx + ', true)">Play</button>' +
            '</div>' +
          '</div>'
        ).join('') + '</div>';
        box.querySelectorAll('.swipe-row[data-sidx]').forEach((row) => {
          const idx = Number(row.getAttribute('data-sidx'));
          attachSwipeRight(row, false, () => addSearchIdx(idx, false));
        });
      } catch (e) {
        status.textContent = 'Search failed on host connection.';
      }
    }

    async function addSearchIdx(idx, playNow) {
      const r = lastSearchResults[idx];
      if (!r || !ws || ws.readyState !== 1) return;
      const addedBy = document.getElementById('nameInput').value.trim() || 'Web Device';
      const status = document.getElementById('searchStatus');
      if (r.type === 'SONG' || r.type === 'VIDEO') {
        if (playNow) {
          ws.send(JSON.stringify({
            type: 'LOAD_TRACK',
            videoId: r.videoId,
            title: r.title,
            artist: r.subtitle || '',
            durationSeconds: r.durationSeconds || 0,
            thumbnailUrl: r.thumbnailUrl || '',
            submittedBy: addedBy,
            isVideo: r.type === 'VIDEO'
          }));
        } else {
          ws.send(JSON.stringify({
            type: 'ENQUEUE_TRACKS',
            playIfIdle: true,
            items: [{
              videoId: r.videoId,
              title: r.title,
              artist: r.subtitle || '',
              durationSeconds: r.durationSeconds || 0,
              thumbnailUrl: r.thumbnailUrl || '',
              addedBy,
              isVideo: r.type === 'VIDEO'
            }]
          }));
        }
        status.textContent = (playNow ? 'Loading "' : 'Queued "') + r.title + '"';
      } else {
        status.textContent = 'Loading ' + r.type.toLowerCase() + ' tracks...';
        const link = r.playlistId ? ('https://music.youtube.com/playlist?list=' + encodeURIComponent(r.playlistId)) : ('https://music.youtube.com/browse/' + encodeURIComponent(r.browseId || ''));
        const resp = await fetch('/api/resolve?url=' + encodeURIComponent(link));
        const data = await resp.json();
        const tracks = data.tracks || [];
        if (tracks.length > 0) {
          if (playNow) {
            const first = tracks[0];
            ws.send(JSON.stringify({
              type: 'LOAD_TRACK',
              videoId: first.videoId,
              title: first.title,
              artist: first.artist || '',
              durationSeconds: first.durationSeconds || 0,
              thumbnailUrl: first.thumbnailUrl || '',
              submittedBy: addedBy,
              isVideo: !!first.isVideo
            }));
            if (tracks.length > 1) {
              ws.send(JSON.stringify({
                type: 'ENQUEUE_TRACKS',
                playIfIdle: false,
                items: tracks.slice(1).map(t => ({ ...t, addedBy }))
              }));
            }
          } else {
            ws.send(JSON.stringify({
              type: 'ENQUEUE_TRACKS',
              playIfIdle: true,
              items: tracks.map(t => ({ ...t, addedBy }))
            }));
          }
          status.textContent = 'Added ' + tracks.length + ' tracks from "' + r.title + '"';
        } else {
          status.textContent = 'Could not load playlist tracks.';
        }
      }
    }

    function playQueueItem(queueItemId) {
      primeAudioGestureOnly();
      if (ws && ws.readyState === 1) ws.send(JSON.stringify({ type: 'PLAY_QUEUE_ITEM', queueItemId }));
    }

    function removeQueueItem(queueItemId) {
      if (ws && ws.readyState === 1) ws.send(JSON.stringify({ type: 'REMOVE_QUEUE_ITEM', queueItemId }));
    }

    function clearQueue() {
      if (ws && ws.readyState === 1) ws.send(JSON.stringify({ type: 'CLEAR_QUEUE' }));
    }

    function sendNext() {
      primeAudioGestureOnly();
      if (ws && ws.readyState === 1) ws.send(JSON.stringify({ type: 'NEXT_TRACK' }));
    }

    function sendPrev() {
      primeAudioGestureOnly();
      if (!ws || ws.readyState !== 1) return;
      const cur = getCurrentPlaybackSeconds();
      if (cur > 4.0) {
        const action = (currentTrack && currentTrack.isPlaying) ? 'PLAY' : 'PAUSE';
        ws.send(JSON.stringify({ type: 'REQUEST_SCHEDULE', action, targetPositionSeconds: 0 }));
      } else {
        ws.send(JSON.stringify({ type: 'PREV_TRACK' }));
      }
    }

    function requestSchedule(action) {
      primeAudioGestureOnly();
      if (!ws || ws.readyState !== 1 || !currentTrack) return;
      const pos = getCurrentPlaybackSeconds();
      ws.send(JSON.stringify({ type: 'REQUEST_SCHEDULE', action, targetPositionSeconds: pos }));
    }

    function adjustNudge(delta) {
      setNudgeExact(manualOffsetMs + delta);
    }

    function setNudgeExact(val) {
      manualOffsetMs = Math.max(-500, Math.min(500, Math.round(val / 5) * 5));
      document.getElementById('nudgeValue').textContent = (manualOffsetMs >= 0 ? '+' : '') + manualOffsetMs + ' ms';
      document.getElementById('nudgeSlider').value = String(manualOffsetMs);
      document.getElementById('nudgeResetBtn').classList.toggle('hidden', manualOffsetMs === 0);
    }
  </script>
</body>
</html>
  """.trimIndent()
}
