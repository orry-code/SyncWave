package com.example.network

object WebClientHtml {
  fun buildHtml(roomCode: String, wsPort: Int): String = """
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
  <title>SyncWave Room $roomCode</title>
  <style>
    :root {
      --bg: #0a0b0f;
      --surface: #13161f;
      --card: #1c202e;
      --border: #272c3d;
      --mint: #00e5b0;
      --blue: #3b82f6;
      --amber: #ffb020;
      --coral: #ff4d6a;
      --text: #f3f6fc;
      --muted: #94a3b8;
    }
    * { box-sizing: border-box; font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif; }
    body { margin: 0; background: var(--bg); color: var(--text); padding: 16px; max-width: 540px; margin-inline: auto; }
    .topbar { display: flex; justify-content: space-between; align-items: center; gap: 8px; margin-bottom: 14px; flex-wrap: wrap; }
    .pill { background: var(--card); border: 1px solid var(--border); border-radius: 999px; padding: 6px 12px; font-size: 12px; font-weight: 600; display: inline-flex; align-items: center; gap: 6px; }
    .pill.ready { border-color: var(--mint); color: var(--mint); }
    .pill.warn { border-color: var(--amber); color: var(--amber); }
    .card { background: var(--surface); border: 1px solid var(--border); border-radius: 18px; padding: 16px; margin-bottom: 14px; }
    .btn { width: 100%; border: none; border-radius: 14px; padding: 14px 16px; font-size: 15px; font-weight: 700; cursor: pointer; }
    .btn-primary { background: var(--mint); color: #05130f; }
    .btn-amber { background: var(--amber); color: #191000; }
    .btn-secondary { background: var(--card); color: var(--text); border: 1px solid var(--border); }
    .row { display: flex; gap: 8px; align-items: center; }
    input { width: 100%; background: var(--card); border: 1px solid var(--border); border-radius: 12px; padding: 12px; color: var(--text); font-size: 14px; }
    .mono { font-family: ui-monospace, SFMono-Regular, Menlo, monospace; }
    #player-wrap { position: relative; width: 100%; aspect-ratio: 16/9; border-radius: 12px; overflow: hidden; background: #000; margin-bottom: 12px; }
    #player { width: 100%; height: 100%; }
    .banner { background: rgba(255, 176, 32, 0.14); border: 1px solid var(--amber); border-radius: 14px; padding: 12px; margin-bottom: 14px; display: none; }
    .roster-item { display: flex; justify-content: space-between; align-items: center; padding: 10px 0; border-bottom: 1px solid var(--border); font-size: 13px; }
    .roster-item:last-child { border-bottom: none; }
    .hidden { display: none !important; }
  </style>
</head>
<body>
  <div class="topbar">
    <div class="pill mono">ROOM <span id="roomCodeLabel">$roomCode</span></div>
    <div class="pill" id="deviceCountPill">0 Devices</div>
    <div class="pill warn" id="unlockStatusPill">Speakers Locked</div>
  </div>

  <div id="joinCard" class="card">
    <h2 style="margin: 0 0 8px">Join SyncWave Room</h2>
    <p style="margin: 0 0 12px; color: var(--muted); font-size: 13px;">Sync your phone speaker to the room clock.</p>
    <a id="openAppLink" href="#" class="btn btn-secondary" style="display:block;text-align:center;text-decoration:none;margin-bottom:10px;">Open in SyncWave App</a>
    <div class="row" style="margin-bottom: 10px">
      <input id="nameInput" placeholder="Your display name (e.g. Alex Phone)" maxlength="24" />
    </div>
    <button class="btn btn-primary" onclick="joinRoom()">Connect in Browser</button>
  </div>
  <script>
    (function() {
      var host = window.location.hostname;
      var httpPort = window.location.port || '8765';
      var el = document.getElementById('openAppLink');
      if (el) {
        el.href = 'syncwave://join?host=' + encodeURIComponent(host) + '&wsPort=$wsPort&httpPort=' + encodeURIComponent(httpPort) + '&code=$roomCode';
      }
    })();
  </script>

  <div id="roomArea" class="hidden">
    <div id="unlockGateCard" class="card" style="border-color: var(--amber);">
      <button class="btn btn-amber" onclick="unlockSpeakers()">Tap to Unlock Speakers</button>
      <p style="margin: 8px 0 0; font-size: 12px; color: var(--muted); text-align: center;">Required so scheduled playback starts automatically at the exact millisecond.</p>
    </div>

    <div id="scheduleBanner" class="banner">
      <div style="display:flex;justify-content:space-between;align-items:center;">
        <strong id="scheduleTitle">Scheduled PLAY</strong>
        <span class="mono" id="scheduleCountdown">0.00s</span>
      </div>
      <div class="mono" id="scheduleWallTime" style="font-size:12px;color:var(--muted);margin-top:4px;"></div>
    </div>

    <div class="card">
      <div id="player-wrap"><div id="player"></div></div>
      <div id="trackTitle" style="font-weight:700;margin-bottom:10px;">No track loaded yet</div>
      <div class="row" style="margin-bottom: 10px;">
        <input id="ytUrlInput" placeholder="Paste YouTube or YT Music URL..." />
        <button class="btn btn-primary" style="width:auto;white-space:nowrap;" onclick="submitUrl()">Paste & Sync</button>
      </div>
      <div class="row">
        <button class="btn btn-secondary" onclick="requestSchedule('PLAY')">Sync Play</button>
        <button class="btn btn-secondary" onclick="requestSchedule('PAUSE')">Sync Pause</button>
      </div>
    </div>

    <div class="card">
      <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:10px;">
        <strong>Acoustic Nudge</strong>
        <span class="mono" id="nudgeValue">0 ms</span>
      </div>
      <div class="row">
        <button class="btn btn-secondary" onclick="adjustNudge(-5)">-5ms</button>
        <button class="btn btn-secondary" onclick="adjustNudge(5)">+5ms</button>
      </div>
      <div style="margin-top:10px;font-size:12px;color:var(--muted);" class="mono">
        Clock Offset: <span id="offsetLabel">0ms</span> | Lead Delay: <span id="delayLabel">5.0s</span>
      </div>
    </div>

    <div class="card">
      <strong style="display:block;margin-bottom:8px;">Connected Phones</strong>
      <div id="rosterList"></div>
    </div>
  </div>

  <script src="https://www.youtube.com/iframe_api"></script>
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
    let pendingVideoId = null;
    let activeSchedule = null;
    let scheduleTimer = null;
    let ntpSamples = [];
    let currentVideoId = null;
    let wakeLock = null;
    let audioCtx = null;

    function syncedNow() { return Date.now() + clockOffsetMs; }

    function onYouTubeIframeAPIReady() {
      ytPlayer = new YT.Player('player', {
        height: '100%',
        width: '100%',
        playerVars: { playsinline: 1, controls: 1, enablejsapi: 1, rel: 0 },
        events: {
          onReady: () => {
            ytReady = true;
            if (pendingVideoId) { loadAndPrime(pendingVideoId); pendingVideoId = null; }
          }
        }
      });
    }

    async function acquireWakeLock() {
      try { if ('wakeLock' in navigator) wakeLock = await navigator.wakeLock.request('screen'); } catch (_) {}
    }

    function unlockSpeakers() {
      try {
        const AudioContext = window.AudioContext || window.webkitAudioContext;
        if (!audioCtx && AudioContext) audioCtx = new AudioContext();
        if (audioCtx && audioCtx.state === 'suspended') audioCtx.resume();
        if (audioCtx) {
          const osc = audioCtx.createOscillator();
          const gain = audioCtx.createGain();
          gain.gain.value = 0.0001;
          osc.connect(gain); gain.connect(audioCtx.destination);
          osc.start(); osc.stop(audioCtx.currentTime + 0.05);
        }
      } catch (_) {}
      speakersUnlocked = true;
      document.getElementById('unlockGateCard').classList.add('hidden');
      const pill = document.getElementById('unlockStatusPill');
      pill.textContent = 'Speakers Unlocked';
      pill.className = 'pill ready';
      if (ws && ws.readyState === 1) ws.send(JSON.stringify({ type: 'AUDIO_UNLOCKED', unlocked: true }));
      if (currentVideoId) loadAndPrime(currentVideoId);
    }

    function joinRoom() {
      const name = (document.getElementById('nameInput').value || 'Web Guest').trim();
      const wsUrl = 'ws://' + window.location.hostname + ':' + WS_PORT;
      ws = new WebSocket(wsUrl);
      ws.onopen = () => {
        document.getElementById('joinCard').classList.add('hidden');
        document.getElementById('roomArea').classList.remove('hidden');
        acquireWakeLock();
        ws.send(JSON.stringify({ type: 'JOIN_ROOM', clientId, displayName: name, role: 'GUEST', roomCode: ROOM_CODE, isAudioUnlocked: speakersUnlocked }));
        runNtpBurst();
        setInterval(runNtpBurst, 15000);
      };
      ws.onmessage = (ev) => handleMsg(JSON.parse(ev.data));
    }

    function runNtpBurst() {
      if (!ws || ws.readyState !== 1) return;
      ntpSamples = [];
      for (let i = 0; i < 5; i++) {
        setTimeout(() => {
          if (ws && ws.readyState === 1) {
            ws.send(JSON.stringify({ type: 'PING', pingId: String(i), clientSendTime: Date.now() }));
          }
        }, i * 40);
      }
    }

    function handleMsg(msg) {
      if (msg.type === 'PONG') {
        const t4 = Date.now();
        const rtt = (t4 - msg.clientSendTime) - (msg.serverSendTime - msg.serverReceiveTime);
        const offset = ((msg.serverReceiveTime - msg.clientSendTime) + (msg.serverSendTime - t4)) / 2;
        ntpSamples.push({ rtt, offset });
        if (ntpSamples.length >= 3) {
          ntpSamples.sort((a, b) => a.rtt - b.rtt);
          clockOffsetMs = Math.round(ntpSamples[0].offset);
          document.getElementById('offsetLabel').textContent = (clockOffsetMs >= 0 ? '+' : '') + clockOffsetMs + 'ms';
          ws.send(JSON.stringify({ type: 'SYNC_STATUS', clockOffsetMs, rttMs: Math.round(ntpSamples[0].rtt) }));
        }
      } else if (msg.type === 'LOAD_TRACK') {
        currentVideoId = msg.videoId;
        loadAndPrime(msg.videoId);
      } else if (msg.type === 'ROOM_STATE') {
        renderRoom(msg);
      } else if (msg.type === 'SCHEDULE_ACTION') {
        scheduleCommand(msg);
      }
    }

    function renderRoom(state) {
      document.getElementById('deviceCountPill').textContent = state.members.length + ' Devices';
      document.getElementById('delayLabel').textContent = Number(state.delaySeconds).toFixed(1) + 's';
      if (state.currentTrack) {
        document.getElementById('trackTitle').textContent = state.currentTrack.title || state.currentTrack.videoId;
        if (!currentVideoId) { currentVideoId = state.currentTrack.videoId; loadAndPrime(currentVideoId); }
      }
      const list = document.getElementById('rosterList');
      list.innerHTML = state.members.map(m =>
        '<div class="roster-item"><div><strong>' + m.displayName + '</strong> <span style="color:var(--muted)">(' + m.role + ')</span></div>' +
        '<div class="mono">' + (m.clockOffsetMs >= 0 ? '+' : '') + m.clockOffsetMs + 'ms · <span style="color:' + (m.readiness === 'READY' ? 'var(--mint)' : 'var(--amber)') + '">' + m.readiness + '</span></div></div>'
      ).join('');
    }

    function loadAndPrime(videoId) {
      if (!ytReady || !ytPlayer) { pendingVideoId = videoId; return; }
      ytPlayer.mute();
      ytPlayer.loadVideoById({ videoId, startSeconds: 0 });
      setTimeout(() => {
        try {
          ytPlayer.pauseVideo();
          ytPlayer.seekTo(0, true);
          ytPlayer.unMute();
          const data = ytPlayer.getVideoData ? ytPlayer.getVideoData() : {};
          const dur = ytPlayer.getDuration ? ytPlayer.getDuration() : 0;
          if (ws && ws.readyState === 1) {
            ws.send(JSON.stringify({ type: 'DEVICE_READY', videoId, title: data.title || videoId, durationSeconds: dur || 0 }));
          }
        } catch (_) {}
      }, 650);
    }

    function scheduleCommand(cmd) {
      activeSchedule = cmd;
      const effectiveTarget = cmd.targetExecutionTime + manualOffsetMs;
      const banner = document.getElementById('scheduleBanner');
      banner.style.display = 'block';
      document.getElementById('scheduleTitle').textContent = 'Scheduled ' + cmd.action;
      document.getElementById('scheduleWallTime').textContent = 'Target: ' + new Date(cmd.targetExecutionTime).toLocaleTimeString();

      let preSeekDone = false;
      function tick() {
        const remaining = effectiveTarget - syncedNow();
        if (remaining <= 400 && !preSeekDone && cmd.action === 'PLAY' && ytPlayer) {
          preSeekDone = true;
          try { ytPlayer.seekTo(cmd.targetPositionSeconds, true); } catch (_) {}
        }
        if (remaining <= 0) {
          document.getElementById('scheduleCountdown').textContent = '0.00s';
          if (ytPlayer) {
            if (cmd.action === 'PLAY') {
              ytPlayer.seekTo(cmd.targetPositionSeconds, true);
              ytPlayer.playVideo();
            } else {
              ytPlayer.pauseVideo();
              ytPlayer.seekTo(cmd.targetPositionSeconds, true);
            }
          }
          setTimeout(() => { banner.style.display = 'none'; }, 1000);
          return;
        }
        document.getElementById('scheduleCountdown').textContent = '-' + (remaining / 1000).toFixed(2) + 's';
        requestAnimationFrame(tick);
      }
      requestAnimationFrame(tick);
    }

    function extractYtId(url) {
      const m = url.match(/(?:v=|youtu\.be\/|shorts\/|embed\/|live\/)([a-zA-Z0-9_-]{11})/);
      return m ? m[1] : (/^[a-zA-Z0-9_-]{11}$/.test(url.trim()) ? url.trim() : null);
    }

    function submitUrl() {
      const id = extractYtId(document.getElementById('ytUrlInput').value);
      if (!id || !ws) return;
      ws.send(JSON.stringify({ type: 'LOAD_TRACK', videoId: id, submittedBy: document.getElementById('nameInput').value || 'Web Guest' }));
      document.getElementById('ytUrlInput').value = '';
    }

    function requestSchedule(action) {
      if (!ws || !ytPlayer) return;
      const pos = ytPlayer.getCurrentTime ? ytPlayer.getCurrentTime() : 0;
      ws.send(JSON.stringify({ type: 'REQUEST_SCHEDULE', action, targetPositionSeconds: pos }));
    }

    function adjustNudge(delta) {
      manualOffsetMs += delta;
      document.getElementById('nudgeValue').textContent = (manualOffsetMs >= 0 ? '+' : '') + manualOffsetMs + ' ms';
    }
  </script>
</body>
</html>
  """.trimIndent()
}
