package app.bettercast.server

/**
 * Static assets for /watch/<id>. Plain CSS/JS strings (no build step, no CDN, no framework) so the
 * page stays a single self-contained HTTP response, consistent with the rest of the server.
 *
 * The player never uses native `controls` or `autoplay` — see the comment on MediaServer.watchPage
 * for why that combination was the source of the "stuck muted" bug this replaces.
 */
object WatchAssets {

    const val BASE_CSS = """
*{box-sizing:border-box}
html{height:100%}
body{margin:0;min-height:100%;background:#0b0d1a;color:#eef0fa;
  font-family:-apple-system,BlinkMacSystemFont,"Segoe UI",Roboto,Helvetica,Arial,sans-serif}
.bc-wrap{max-width:960px;margin:0 auto;padding:16px 16px 32px}
.bc-title{margin:14px 2px 2px;font-size:17px;font-weight:600;line-height:1.3}
.bc-hint{margin:6px 2px 0;font-size:13px;color:#9aa0c3}
.bc-link{color:#5ee7ff;text-decoration:none}
.bc-link:hover{text-decoration:underline}
p{margin:12px 2px}
"""

    const val PLAYER_CSS = """
.bc-player{position:relative;width:100%;background:#000;border-radius:12px;overflow:hidden;
  box-shadow:0 8px 30px rgba(0,0,0,.45)}
.bc-player video{display:block;width:100%;max-height:80vh;background:#000}
.bc-player audio{display:block;width:0;height:0;opacity:0;position:absolute}
.bc-player[data-kind="audio"]{min-height:220px;
  background:linear-gradient(160deg,#1b1f3b 0%,#0b0d1a 100%)}
.bc-cover{position:absolute;inset:0;display:flex;align-items:center;justify-content:center;
  color:#3c4270;pointer-events:none}
.bc-cover svg{width:72px;height:72px}

.bc-bigplay{position:absolute;top:50%;left:50%;transform:translate(-50%,-50%);width:68px;height:68px;
  border-radius:50%;border:none;background:rgba(10,12,26,.55);color:#fff;display:flex;
  align-items:center;justify-content:center;cursor:pointer;transition:background .15s,opacity .15s,visibility .15s}
.bc-bigplay:hover{background:rgba(10,12,26,.75)}
.bc-bigplay svg{width:30px;height:30px;margin-left:3px}
.bc-bigplay[hidden]{display:none}

.bc-spinner{position:absolute;top:50%;left:50%;width:44px;height:44px;margin:-22px 0 0 -22px;
  border:3px solid rgba(255,255,255,.25);border-top-color:#fff;border-radius:50%;
  animation:bc-spin .8s linear infinite;pointer-events:none}
.bc-spinner[hidden]{display:none}
@keyframes bc-spin{to{transform:rotate(360deg)}}

.bc-error{position:absolute;inset:0;display:flex;flex-direction:column;align-items:center;
  justify-content:center;gap:8px;background:rgba(8,9,20,.92);text-align:center;padding:24px}
.bc-error[hidden]{display:none}
.bc-error p{margin:0;font-size:14px;color:#eef0fa}

.bc-controls{position:absolute;left:0;right:0;bottom:0;padding:10px 12px 10px;
  background:linear-gradient(to top,rgba(0,0,0,.85),rgba(0,0,0,0));
  opacity:1;transition:opacity .2s,visibility .2s}
.bc-player[data-kind="audio"] .bc-controls{position:relative;background:none;padding:14px}
.bc-player.bc-idle .bc-controls{opacity:0;visibility:hidden}
.bc-player.bc-idle{cursor:none}

.bc-row{display:flex;align-items:center;gap:10px}
.bc-seekrow{margin-bottom:6px}
.bc-toolrow{flex-wrap:wrap}
.bc-time{font-variant-numeric:tabular-nums;font-size:12px;color:#d6d9ee;min-width:42px;text-align:center}

.bc-seekwrap{position:relative;flex:1;height:18px;display:flex;align-items:center}
.bc-buffered{position:absolute;left:0;top:7px;height:4px;width:0%;background:rgba(255,255,255,.3);
  border-radius:2px;pointer-events:none}
input[type=range]{-webkit-appearance:none;appearance:none;background:transparent;cursor:pointer;margin:0}
input.bc-seek{position:relative;width:100%;height:18px;z-index:1}
input.bc-seek::-webkit-slider-runnable-track{height:4px;border-radius:2px;background:rgba(255,255,255,.18)}
input.bc-seek::-moz-range-track{height:4px;border-radius:2px;background:rgba(255,255,255,.18)}
input.bc-seek::-webkit-slider-thumb{-webkit-appearance:none;width:13px;height:13px;border-radius:50%;
  background:#5ee7ff;margin-top:-4.5px}
input.bc-seek::-moz-range-thumb{width:13px;height:13px;border:none;border-radius:50%;background:#5ee7ff}

.bc-btn{background:none;border:none;color:#eef0fa;width:38px;height:38px;border-radius:8px;
  display:flex;align-items:center;justify-content:center;cursor:pointer;flex:none}
.bc-btn:hover{background:rgba(255,255,255,.12)}
.bc-btn svg{width:22px;height:22px}
.bc-btn[hidden]{display:none}

.bc-vol{width:80px;height:30px}
.bc-vol::-webkit-slider-runnable-track{height:4px;border-radius:2px;background:rgba(255,255,255,.25)}
.bc-vol::-moz-range-track{height:4px;border-radius:2px;background:rgba(255,255,255,.25)}
.bc-vol::-webkit-slider-thumb{-webkit-appearance:none;width:11px;height:11px;border-radius:50%;
  background:#fff;margin-top:-3.5px}
.bc-vol::-moz-range-thumb{width:11px;height:11px;border:none;border-radius:50%;background:#fff}

.bc-spacer{flex:1}
.bc-speed{background:rgba(255,255,255,.1);color:#eef0fa;border:1px solid rgba(255,255,255,.2);
  border-radius:6px;font-size:12px;padding:5px 4px;flex:none}

@media (max-width:420px){
  .bc-vol{display:none}
  .bc-time{min-width:34px;font-size:11px}
  .bc-btn{width:34px;height:34px}
  .bc-btn svg{width:19px;height:19px}
  .bc-speed{font-size:11px;padding:4px}
}
"""

    private val ICON_PLAY = svg("M8 5v14l11-7z")
    private val ICON_PAUSE = svg("M6 19h4V5H6v14zm8-14v14h4V5h-4z")
    private val ICON_VOL_HIGH = svg(
        "M3 9v6h4l5 5V4L7 9H3zm13.5 3c0-1.77-1.02-3.29-2.5-4.03v8.05c1.48-.73 2.5-2.25 2.5-4.02zM14 " +
            "3.23v2.06c2.89.86 5 3.54 5 6.71s-2.11 5.85-5 6.71v2.06c4.01-.91 7-4.49 7-8.77s-2.99-7.86-7-8.77z",
    )
    private val ICON_VOL_LOW = svg("M3 9v6h4l5 5V4L7 9H3zm11 2.97c0-1.3-.74-2.42-1.82-2.97v5.93c1.08-.54 1.82-1.66 1.82-2.96z")
    private val ICON_VOL_MUTE = svg(
        "M16.5 12c0-1.77-1.02-3.29-2.5-4.03v2.21l2.45 2.45c.03-.2.05-.41.05-.63zm2.5 0c0 .94-.2 1.82-.54 2.64l1.51 " +
            "1.51C20.63 14.91 21 13.5 21 12c0-4.28-2.99-7.86-7-8.77v2.06c2.89.86 5 3.54 5 6.71zM4.27 3 3 4.27 7.73 " +
            "9H3v6h4l5 5v-6.73l4.25 4.25c-.67.52-1.42.93-2.25 1.18v2.06c1.38-.31 2.63-.95 3.69-1.8L19.73 21 21 " +
            "19.73l-9-9L4.27 3zM12 4 9.91 6.09 12 8.18V4z",
    )
    private val ICON_FS_ENTER = svg(
        "M7 14H5v5h5v-2H7v-3zm-2-4h2V7h3V5H5v5zm12 7h-3v2h5v-5h-2v3zM14 5v2h3v3h2V5h-5z",
    )
    private val ICON_FS_EXIT = svg(
        "M5 16h3v3h2v-5H5v2zm3-8H5v2h5V5H8v3zm6 11h2v-3h3v-2h-5v5zm2-11V5h-2v5h5V8h-3z",
    )
    private val ICON_PIP = svg("M19 7h-8v6h8V7zm2-4H3c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h18c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zm0 16.01H3V4.98h18v14.03z")
    private val ICON_MUSIC = """<svg viewBox="0 0 24 24" fill="currentColor"><path d="M12 3v10.55A4 4 0 1 0 14 17V7h4V3h-6z"/></svg>"""

    private fun svg(path: String) = """<svg viewBox="0 0 24 24" fill="currentColor"><path d="$path"/></svg>"""

    fun overlayAndControlsHtml(isVideo: Boolean, src: String): String {
        val cover = if (isVideo) "" else """<div class="bc-cover">$ICON_MUSIC</div>"""
        val fsButtons = if (isVideo) {
            """<button class="bc-btn" id="bcPip" type="button" aria-label="Picture in picture">$ICON_PIP</button>""" +
                """<button class="bc-btn" id="bcFull" type="button" aria-label="Fullscreen">$ICON_FS_ENTER</button>"""
        } else ""
        return cover +
            """<button class="bc-bigplay" id="bcBigPlay" type="button" aria-label="Play">$ICON_PLAY</button>""" +
            """<div class="bc-spinner" id="bcSpinner" hidden></div>""" +
            """<div class="bc-error" id="bcError" hidden><p>This browser can't play this file.</p>""" +
            """<a class="bc-link" id="bcErrorLink" href="$src">Open the direct link in VLC</a></div>""" +
            """<div class="bc-controls" id="bcControls">""" +
            """<div class="bc-row bc-seekrow">""" +
            """<span class="bc-time" id="bcCur">0:00</span>""" +
            """<div class="bc-seekwrap"><div class="bc-buffered" id="bcBuffered"></div>""" +
            """<input type="range" class="bc-seek" id="bcSeek" min="0" max="1000" step="1" value="0" aria-label="Seek"></div>""" +
            """<span class="bc-time" id="bcDur">0:00</span></div>""" +
            """<div class="bc-row bc-toolrow">""" +
            """<button class="bc-btn" id="bcPlay" type="button" aria-label="Play">$ICON_PLAY</button>""" +
            """<button class="bc-btn" id="bcMute" type="button" aria-label="Mute">$ICON_VOL_HIGH</button>""" +
            """<input type="range" class="bc-vol" id="bcVol" min="0" max="1" step="0.01" value="1" aria-label="Volume">""" +
            """<span class="bc-spacer"></span>""" +
            """<select class="bc-speed" id="bcSpeed" aria-label="Playback speed">""" +
            listOf(0.5, 0.75, 1.0, 1.25, 1.5, 1.75, 2.0).joinToString("") {
                val v = if (it == it.toLong().toDouble()) it.toLong().toString() else it.toString()
                val sel = if (it == 1.0) " selected" else ""
                """<option value="$v"$sel>${v}x</option>"""
            } +
            """</select>$fsButtons</div></div>"""
    }

    /**
     * Vanilla JS, no template literals (avoids any ambiguity with this file's own string
     * interpolation) and no external dependencies. Reads/writes `media.muted` and `media.volume`
     * directly on every change so mute state can never silently drift from the UI (the original bug).
     */
    fun playerJs(): String = """
(function () {
  var player = document.getElementById('bcPlayer');
  var media = document.getElementById('bcMedia');
  if (!player || !media) return;
  var isVideo = media.tagName === 'VIDEO';

  var bigPlay = document.getElementById('bcBigPlay');
  var spinner = document.getElementById('bcSpinner');
  var errorBox = document.getElementById('bcError');
  var controls = document.getElementById('bcControls');
  var playBtn = document.getElementById('bcPlay');
  var muteBtn = document.getElementById('bcMute');
  var volSlider = document.getElementById('bcVol');
  var speedSel = document.getElementById('bcSpeed');
  var seek = document.getElementById('bcSeek');
  var buffered = document.getElementById('bcBuffered');
  var curEl = document.getElementById('bcCur');
  var durEl = document.getElementById('bcDur');
  var pipBtn = document.getElementById('bcPip');
  var fullBtn = document.getElementById('bcFull');

  var ICON_PLAY = '""" + ICON_PLAY + """';
  var ICON_PAUSE = '""" + ICON_PAUSE + """';
  var ICON_VOL_HIGH = '""" + ICON_VOL_HIGH + """';
  var ICON_VOL_LOW = '""" + ICON_VOL_LOW + """';
  var ICON_VOL_MUTE = '""" + ICON_VOL_MUTE + """';
  var ICON_FS_ENTER = '""" + ICON_FS_ENTER + """';
  var ICON_FS_EXIT = '""" + ICON_FS_EXIT + """';

  var scrubbing = false;
  var lastVolume = 1;
  var idleTimer = null;

  function fmt(sec) {
    if (!isFinite(sec) || sec < 0) return '--:--';
    sec = Math.floor(sec);
    var h = Math.floor(sec / 3600);
    var m = Math.floor((sec % 3600) / 60);
    var s = sec % 60;
    var mm = (h > 0 && m < 10 ? '0' : '') + m;
    var ss = (s < 10 ? '0' : '') + s;
    return h > 0 ? (h + ':' + mm + ':' + ss) : (m + ':' + ss);
  }

  function readStored(key, fallback) {
    try {
      var v = window.localStorage.getItem(key);
      return v === null ? fallback : v;
    } catch (e) { return fallback; }
  }
  function writeStored(key, value) {
    try { window.localStorage.setItem(key, value); } catch (e) { /* private mode: ignore */ }
  }

  // --- volume / mute: single source of truth, called from every entry point so state can't drift
  function updateVolumeUi() {
    var muted = media.muted || media.volume === 0;
    volSlider.value = muted ? 0 : media.volume;
    muteBtn.innerHTML = muted ? ICON_VOL_MUTE : (media.volume < 0.5 ? ICON_VOL_LOW : ICON_VOL_HIGH);
    muteBtn.setAttribute('aria-label', muted ? 'Unmute' : 'Mute');
  }

  media.muted = false;
  var storedVol = parseFloat(readStored('bc-volume', '1'));
  if (!isNaN(storedVol)) media.volume = Math.min(1, Math.max(0, storedVol));
  if (readStored('bc-muted', '0') === '1') media.muted = true;
  lastVolume = media.volume || 1;
  updateVolumeUi();

  function togglePlay() {
    if (media.paused || media.ended) { media.play().catch(function () {}); } else { media.pause(); }
  }

  function togglePlayIcon() {
    var playing = !media.paused && !media.ended;
    playBtn.innerHTML = playing ? ICON_PAUSE : ICON_PLAY;
    playBtn.setAttribute('aria-label', playing ? 'Pause' : 'Play');
    bigPlay.hidden = playing;
  }

  media.addEventListener('play', function () { togglePlayIcon(); resetIdle(); });
  media.addEventListener('pause', function () { togglePlayIcon(); showControls(); });
  media.addEventListener('ended', function () { togglePlayIcon(); showControls(); });
  media.addEventListener('volumechange', updateVolumeUi);

  media.addEventListener('loadedmetadata', function () {
    durEl.textContent = fmt(media.duration);
  });
  media.addEventListener('timeupdate', function () {
    if (scrubbing) return;
    curEl.textContent = fmt(media.currentTime);
    if (media.duration > 0) seek.value = String(Math.round((media.currentTime / media.duration) * 1000));
  });
  media.addEventListener('progress', function () {
    try {
      if (media.buffered.length && media.duration > 0) {
        var end = media.buffered.end(media.buffered.length - 1);
        buffered.style.width = Math.min(100, (end / media.duration) * 100) + '%';
      }
    } catch (e) { /* buffered can throw before any data has arrived */ }
  });
  media.addEventListener('waiting', function () { spinner.hidden = false; });
  media.addEventListener('playing', function () { spinner.hidden = true; errorBox.hidden = true; });
  media.addEventListener('canplay', function () { spinner.hidden = true; });
  media.addEventListener('error', function () {
    spinner.hidden = true;
    errorBox.hidden = false;
    bigPlay.hidden = true;
  });

  bigPlay.addEventListener('click', togglePlay);
  playBtn.addEventListener('click', togglePlay);
  if (isVideo) media.addEventListener('click', togglePlay);

  seek.addEventListener('input', function () {
    scrubbing = true;
    if (media.duration > 0) curEl.textContent = fmt((parseInt(seek.value, 10) / 1000) * media.duration);
  });
  function commitSeek() {
    if (media.duration > 0) media.currentTime = (parseInt(seek.value, 10) / 1000) * media.duration;
    scrubbing = false;
  }
  seek.addEventListener('change', commitSeek);
  seek.addEventListener('mouseup', commitSeek);
  seek.addEventListener('touchend', commitSeek);

  volSlider.addEventListener('input', function () {
    var v = parseFloat(volSlider.value);
    media.volume = v;
    media.muted = v === 0;
    if (v > 0) lastVolume = v;
    writeStored('bc-volume', String(v));
    writeStored('bc-muted', media.muted ? '1' : '0');
  });
  muteBtn.addEventListener('click', function () {
    if (media.muted || media.volume === 0) {
      media.muted = false;
      media.volume = lastVolume > 0 ? lastVolume : 1;
    } else {
      lastVolume = media.volume || 1;
      media.muted = true;
    }
    writeStored('bc-volume', String(media.volume));
    writeStored('bc-muted', media.muted ? '1' : '0');
  });

  speedSel.addEventListener('change', function () {
    media.playbackRate = parseFloat(speedSel.value);
  });

  function stepSpeed(dir) {
    var opts = speedSel.options, idx = speedSel.selectedIndex;
    var next = idx + dir;
    if (next < 0 || next >= opts.length) return;
    speedSel.selectedIndex = next;
    media.playbackRate = parseFloat(speedSel.value);
  }

  function inFullscreen() {
    return !!(document.fullscreenElement || document.webkitFullscreenElement || document.msFullscreenElement);
  }
  function toggleFullscreen() {
    if (!isVideo) return;
    if (inFullscreen()) {
      if (document.exitFullscreen) document.exitFullscreen().catch(function () {});
      else if (document.webkitExitFullscreen) document.webkitExitFullscreen();
      else if (document.msExitFullscreen) document.msExitFullscreen();
      return;
    }
    if (player.requestFullscreen) player.requestFullscreen().catch(function () {});
    else if (player.webkitRequestFullscreen) player.webkitRequestFullscreen();
    else if (player.msRequestFullscreen) player.msRequestFullscreen();
    else if (media.webkitEnterFullscreen) media.webkitEnterFullscreen(); // iOS Safari: video-only API
  }
  ['fullscreenchange', 'webkitfullscreenchange', 'msfullscreenchange'].forEach(function (ev) {
    document.addEventListener(ev, function () {
      if (fullBtn) fullBtn.innerHTML = inFullscreen() ? ICON_FS_EXIT : ICON_FS_ENTER;
    });
  });
  if (fullBtn) fullBtn.addEventListener('click', toggleFullscreen);
  else if (!isVideo) { /* no fullscreen control for audio by design */ }

  var pipSupported = isVideo && document.pictureInPictureEnabled && !media.disablePictureInPicture;
  if (pipBtn) {
    if (!pipSupported) {
      pipBtn.hidden = true;
    } else {
      pipBtn.addEventListener('click', function () {
        if (document.pictureInPictureElement) {
          document.exitPictureInPicture().catch(function () {});
        } else {
          media.requestPictureInPicture().catch(function () {});
        }
      });
    }
  }

  function showControls() {
    player.classList.remove('bc-idle');
    if (idleTimer) clearTimeout(idleTimer);
    if (!media.paused) idleTimer = setTimeout(function () { player.classList.add('bc-idle'); }, 3000);
  }
  function resetIdle() { showControls(); }
  ['mousemove', 'mousedown', 'touchstart', 'keydown'].forEach(function (ev) {
    player.addEventListener(ev, showControls, { passive: true });
  });
  showControls();

  document.addEventListener('keydown', function (e) {
    var tag = (e.target && e.target.tagName) || '';
    if (tag === 'INPUT' || tag === 'SELECT' || tag === 'TEXTAREA') return;
    switch (e.key) {
      case ' ':
      case 'k':
        e.preventDefault(); togglePlay(); break;
      case 'ArrowRight':
        e.preventDefault(); media.currentTime = Math.min(media.duration || Infinity, media.currentTime + (e.shiftKey ? 10 : 5)); break;
      case 'ArrowLeft':
        e.preventDefault(); media.currentTime = Math.max(0, media.currentTime - (e.shiftKey ? 10 : 5)); break;
      case 'ArrowUp':
        e.preventDefault(); volSlider.value = String(Math.min(1, (media.muted ? 0 : media.volume) + 0.05));
        volSlider.dispatchEvent(new Event('input')); break;
      case 'ArrowDown':
        e.preventDefault(); volSlider.value = String(Math.max(0, (media.muted ? 0 : media.volume) - 0.05));
        volSlider.dispatchEvent(new Event('input')); break;
      case 'm':
        muteBtn.click(); break;
      case 'f':
        toggleFullscreen(); break;
      case 'p':
        if (pipBtn && !pipBtn.hidden) pipBtn.click(); break;
      case ',':
      case '<':
        stepSpeed(-1); break;
      case '.':
      case '>':
        stepSpeed(1); break;
      default:
        if (e.key >= '0' && e.key <= '9' && media.duration > 0) {
          media.currentTime = (parseInt(e.key, 10) / 10) * media.duration;
        }
    }
  });
})();
"""
}
