package com.example.network

object WebPortalHtml {

    fun buildPortalPage(deviceName: String, requiresPin: Boolean): String {
        val safeName = deviceName
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")

        return """
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>$safeName — Smart Share LAN</title>
  <style>
    :root {
      --bg: #0b1120;
      --card: #131c31;
      --card-border: #1e2d4d;
      --text: #eef4ff;
      --muted: #8ea3c6;
      --accent: #22d3ee;
      --accent-2: #00d1b2;
      --danger: #f87171;
      --radius: 16px;
    }
    * { box-sizing: border-box; margin: 0; padding: 0; }
    body {
      font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
      background: radial-gradient(circle at top right, #122942 0%, var(--bg) 52%);
      color: var(--text);
      min-height: 100vh;
      padding: 20px;
      line-height: 1.45;
    }
    .wrap { max-width: 920px; margin: 0 auto; }
    header {
      display: flex; align-items: center; justify-content: space-between;
      gap: 12px; flex-wrap: wrap; margin-bottom: 16px;
      padding: 18px 20px; border-radius: var(--radius);
      background: var(--card); border: 1px solid var(--card-border);
    }
    .brand { display: flex; align-items: center; gap: 12px; }
    .dot {
      width: 12px; height: 12px; border-radius: 50%;
      background: var(--accent-2);
      box-shadow: 0 0 0 6px rgba(0, 209, 178, 0.18);
    }
    h1 { font-size: 1.2rem; font-weight: 700; }
    .sub { font-size: 0.85rem; color: var(--muted); }
    .tabs {
      display: flex; gap: 8px; flex-wrap: wrap; margin-bottom: 16px;
    }
    .tab {
      background: var(--card); color: var(--muted);
      border: 1px solid var(--card-border); border-radius: 999px;
      padding: 9px 18px; font-weight: 600; font-size: 0.88rem; cursor: pointer;
    }
    .tab.active {
      background: linear-gradient(135deg, var(--accent), var(--accent-2));
      color: #06131f; border-color: transparent;
    }
    .card {
      background: var(--card); border: 1px solid var(--card-border);
      border-radius: var(--radius); padding: 18px 20px; margin-bottom: 16px;
    }
    .card-title {
      font-size: 0.95rem; font-weight: 600; margin-bottom: 12px;
      display: flex; align-items: center; justify-content: space-between;
    }
    .badge {
      font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
      font-size: 0.78rem; color: var(--accent);
      background: rgba(34, 211, 238, 0.12);
      padding: 3px 10px; border-radius: 999px;
    }
    .list { display: flex; flex-direction: column; gap: 10px; }
    .row {
      display: flex; align-items: center; justify-content: space-between;
      gap: 12px; padding: 12px 14px; border-radius: 12px;
      background: rgba(255, 255, 255, 0.03); border: 1px solid rgba(255,255,255,0.06);
    }
    .file-info { min-width: 0; flex: 1; }
    .file-name { font-weight: 600; font-size: 0.93rem; word-break: break-all; }
    .file-meta { font-size: 0.78rem; color: var(--muted); font-family: ui-monospace, monospace; }
    button, .btn {
      appearance: none; border: none; cursor: pointer; text-decoration: none;
      display: inline-flex; align-items: center; justify-content: center;
      padding: 9px 15px; border-radius: 10px; font-weight: 600; font-size: 0.86rem;
      background: linear-gradient(135deg, var(--accent), var(--accent-2));
      color: #06131f; white-space: nowrap; transition: opacity .15s;
    }
    button:hover, .btn:hover { opacity: 0.9; }
    button.ghost, .btn.ghost {
      background: rgba(255,255,255,0.08); color: var(--text);
    }
    .gallery-grid {
      display: grid;
      grid-template-columns: repeat(auto-fill, minmax(170px, 1fr));
      gap: 12px;
    }
    .media-card {
      background: #0c1425; border: 1px solid var(--card-border);
      border-radius: 14px; overflow: hidden; cursor: pointer;
      display: flex; flex-direction: column; transition: border-color .15s;
    }
    .media-card:hover { border-color: var(--accent); }
    .media-thumb {
      width: 100%; aspect-ratio: 16 / 10; object-fit: cover;
      background: #080e1a; display: flex; align-items: center; justify-content: center;
      position: relative; color: var(--accent); font-size: 2rem; font-weight: 700;
    }
    .media-thumb img { width: 100%; height: 100%; object-fit: cover; display: block; }
    .media-tag {
      position: absolute; top: 8px; right: 8px;
      font-family: ui-monospace, monospace; font-size: 0.68rem; font-weight: 700;
      padding: 2px 7px; border-radius: 999px;
      background: rgba(11,17,32,0.82); color: var(--accent);
      border: 1px solid rgba(34,211,238,0.35);
    }
    .media-caption { padding: 10px; }
    .media-title {
      font-size: 0.84rem; font-weight: 600;
      white-space: nowrap; overflow: hidden; text-overflow: ellipsis;
    }
    .lightbox {
      position: fixed; inset: 0; z-index: 100;
      background: rgba(5, 10, 20, 0.92); backdrop-filter: blur(8px);
      display: flex; align-items: center; justify-content: center; padding: 20px;
    }
    .lightbox-box {
      width: 100%; max-width: 900px;
      background: var(--card); border: 1px solid var(--card-border);
      border-radius: 20px; padding: 16px;
    }
    .lightbox-head {
      display: flex; align-items: center; justify-content: space-between;
      gap: 12px; margin-bottom: 12px;
    }
    .lightbox-body {
      background: #070d18; border-radius: 14px; overflow: hidden;
      display: flex; align-items: center; justify-content: center;
      min-height: 220px; max-height: 70vh;
    }
    .lightbox-body img, .lightbox-body video {
      max-width: 100%; max-height: 70vh; width: auto; height: auto;
    }
    .lightbox-body audio { width: 92%; margin: 40px auto; }
    .drop {
      border: 1.5px dashed rgba(34, 211, 238, 0.45);
      border-radius: 14px; padding: 24px 16px; text-align: center;
      background: rgba(34, 211, 238, 0.04); cursor: pointer;
    }
    .drop.over { background: rgba(34, 211, 238, 0.14); border-color: var(--accent); }
    textarea, input[type="password"], input[type="text"] {
      width: 100%; background: #0c1425; color: var(--text);
      border: 1px solid var(--card-border); border-radius: 10px;
      padding: 10px 12px; font-size: 0.92rem; font-family: inherit;
    }
    textarea { min-height: 76px; resize: vertical; margin-bottom: 10px; }
    .note-text { white-space: pre-wrap; word-break: break-word; font-size: 0.92rem; }
    .status { font-size: 0.84rem; color: var(--accent); margin-top: 8px; min-height: 18px; }
    .error { color: var(--danger); }
    .hidden { display: none !important; }
    .pin-gate { max-width: 380px; margin: 72px auto; text-align: center; }
    .pin-gate h2 { margin-bottom: 8px; }
    .pin-gate p { color: var(--muted); font-size: 0.9rem; margin-bottom: 16px; }
    .pin-input { text-align: center; letter-spacing: 0.4em; font-size: 1.4rem; margin-bottom: 12px; }
    .progress {
      width: 100%; height: 6px; background: rgba(255,255,255,0.08);
      border-radius: 999px; overflow: hidden; margin-top: 10px;
    }
    .progress > div {
      height: 100%; width: 0%;
      background: linear-gradient(90deg, var(--accent), var(--accent-2));
      transition: width .1s;
    }
  </style>
</head>
<body>
  <div id="pinGate" class="card pin-gate hidden">
    <h2>PIN Required</h2>
    <p>Enter the 4-digit PIN displayed on <strong>$safeName</strong> to access shared files and media.</p>
    <input id="pinField" class="pin-input" type="password" inputmode="numeric" maxlength="4" placeholder="••••" />
    <button style="width:100%;" onclick="submitPin()">Unlock Portal</button>
    <div id="pinError" class="status error"></div>
  </div>

  <div id="portal" class="wrap hidden">
    <header>
      <div class="brand">
        <div class="dot"></div>
        <div>
          <h1>$safeName</h1>
          <div class="sub">Smart Share LAN • Files, Streaming Gallery &amp; Clipboard</div>
        </div>
      </div>
      <button class="ghost" onclick="refreshAll()">Refresh</button>
    </header>

    <div class="tabs">
      <button id="tabFilesBtn" class="tab active" onclick="switchTab('files')">Files &amp; Upload</button>
      <button id="tabGalleryBtn" class="tab" onclick="switchTab('gallery')">Streaming Gallery</button>
      <button id="tabNotesBtn" class="tab" onclick="switchTab('notes')">Clipboard Notes</button>
    </div>

    <div id="viewFiles">
      <section class="card">
        <div class="card-title">
          <span>Shared Files</span>
          <span id="fileCount" class="badge">0 files</span>
        </div>
        <div id="fileList" class="list">
          <div class="sub">Loading…</div>
        </div>
      </section>

      <section class="card">
        <div class="card-title">
          <span>Send Files to Phone</span>
          <span class="badge">Upload</span>
        </div>
        <div id="dropZone" class="drop" onclick="document.getElementById('picker').click()">
          <div style="font-weight:600; margin-bottom:4px;">Drop files here or click to browse</div>
          <div class="sub">Transfers stay directly inside your local Wi-Fi network</div>
          <input id="picker" type="file" multiple class="hidden" onchange="uploadFiles(this.files)" />
        </div>
        <div id="uploadBar" class="progress hidden"><div id="uploadFill"></div></div>
        <div id="uploadStatus" class="status"></div>
      </section>
    </div>

    <div id="viewGallery" class="hidden">
      <section class="card">
        <div class="card-title">
          <span>Media Gallery &amp; Streaming</span>
          <span id="mediaCount" class="badge">0 items</span>
        </div>
        <div id="galleryGrid" class="gallery-grid">
          <div class="sub">Loading media…</div>
        </div>
      </section>
    </div>

    <div id="viewNotes" class="hidden">
      <section class="card">
        <div class="card-title">
          <span>LAN Clipboard Notes</span>
          <span id="noteCount" class="badge">0 notes</span>
        </div>
        <textarea id="noteInput" placeholder="Paste a link, code snippet, or note to send to the phone…"></textarea>
        <div style="display:flex; justify-content:flex-end;">
          <button onclick="sendNote()">Send Note</button>
        </div>
        <div id="noteStatus" class="status"></div>
        <div id="noteList" class="list" style="margin-top:12px;"></div>
      </section>
    </div>
  </div>

  <div id="lightbox" class="lightbox hidden" onclick="if(event.target===this) closePlayer()">
    <div class="lightbox-box">
      <div class="lightbox-head">
        <div class="file-info">
          <div id="lbTitle" class="file-name"></div>
          <div id="lbMeta" class="file-meta"></div>
        </div>
        <div style="display:flex; gap:8px;">
          <a id="lbDownload" class="btn ghost" href="#">Download</a>
          <button class="ghost" onclick="closePlayer()">Close</button>
        </div>
      </div>
      <div id="lbBody" class="lightbox-body"></div>
    </div>
  </div>

  <script>
    const REQUIRES_PIN = ${if (requiresPin) "true" else "false"};
    let pin = localStorage.getItem('smart_share_pin') || '';

    function headers(extra = {}) {
      const h = { ...extra };
      if (pin) h['X-Share-Pin'] = pin;
      return h;
    }
    function withPin(path) {
      return pin ? path + (path.includes('?') ? '&' : '?') + 'pin=' + encodeURIComponent(pin) : path;
    }
    function formatBytes(b) {
      if (!b) return '0 B';
      const u = ['B','KB','MB','GB','TB'];
      let i = 0, v = b;
      while (v >= 1024 && i < u.length - 1) { v /= 1024; i++; }
      return (i === 0 ? v.toFixed(0) : v.toFixed(1)) + ' ' + u[i];
    }
    function switchTab(name) {
      ['files','gallery','notes'].forEach(t => {
        document.getElementById('view' + t.charAt(0).toUpperCase() + t.slice(1)).classList.toggle('hidden', t !== name);
        document.getElementById('tab' + t.charAt(0).toUpperCase() + t.slice(1) + 'Btn').classList.toggle('active', t === name);
      });
    }
    function showGate(errMsg) {
      document.getElementById('pinGate').classList.remove('hidden');
      document.getElementById('portal').classList.add('hidden');
      document.getElementById('pinError').textContent = errMsg || '';
    }
    function showPortal() {
      document.getElementById('pinGate').classList.add('hidden');
      document.getElementById('portal').classList.remove('hidden');
    }
    async function submitPin() {
      pin = document.getElementById('pinField').value.trim();
      localStorage.setItem('smart_share_pin', pin);
      await refreshAll();
    }
    function openPlayer(item) {
      const lb = document.getElementById('lightbox');
      const body = document.getElementById('lbBody');
      document.getElementById('lbTitle').textContent = item.name;
      document.getElementById('lbMeta').textContent = formatBytes(item.size) + ' • ' + item.mime + ' • ' + item.source;
      document.getElementById('lbDownload').href = withPin(item.downloadPath);
      body.innerHTML = '';
      const src = withPin(item.streamPath);
      if (item.mime.startsWith('image/')) {
        const img = document.createElement('img');
        img.src = src; img.alt = item.name;
        body.appendChild(img);
      } else if (item.mime.startsWith('video/')) {
        const video = document.createElement('video');
        video.src = src; video.controls = true; video.autoplay = true; video.playsInline = true;
        body.appendChild(video);
      } else if (item.mime.startsWith('audio/')) {
        const audio = document.createElement('audio');
        audio.src = src; audio.controls = true; audio.autoplay = true;
        body.appendChild(audio);
      }
      lb.classList.remove('hidden');
    }
    function closePlayer() {
      const body = document.getElementById('lbBody');
      body.innerHTML = '';
      document.getElementById('lightbox').classList.add('hidden');
    }
    async function refreshAll() {
      const res = await fetch('/api/files', { headers: headers() });
      if (res.status === 401) { showGate(pin ? 'Incorrect PIN. Try again.' : ''); return; }
      if (!res.ok) return;
      showPortal();
      const files = await res.json();
      document.getElementById('fileCount').textContent = files.length + (files.length === 1 ? ' file' : ' files');
      const fl = document.getElementById('fileList');
      fl.innerHTML = '';
      if (files.length === 0) {
        fl.innerHTML = '<div class="sub">No files queued on the phone yet.</div>';
      } else {
        files.forEach(f => {
          const row = document.createElement('div');
          row.className = 'row';
          const info = document.createElement('div');
          info.className = 'file-info';
          const nm = document.createElement('div');
          nm.className = 'file-name';
          nm.textContent = f.name;
          const mt = document.createElement('div');
          mt.className = 'file-meta';
          mt.textContent = formatBytes(f.size) + ' • ' + (f.mime || 'file');
          info.appendChild(nm); info.appendChild(mt);
          const a = document.createElement('a');
          a.className = 'btn';
          a.href = withPin('/download/' + f.id);
          a.textContent = 'Download';
          row.appendChild(info); row.appendChild(a);
          fl.appendChild(row);
        });
      }

      const mres = await fetch('/api/media', { headers: headers() });
      if (mres.ok) {
        const media = await mres.json();
        document.getElementById('mediaCount').textContent = media.length + (media.length === 1 ? ' item' : ' items');
        const grid = document.getElementById('galleryGrid');
        grid.innerHTML = '';
        if (media.length === 0) {
          grid.innerHTML = '<div class="sub">No photos, videos, or audio available yet.</div>';
        } else {
          media.forEach(m => {
            const card = document.createElement('div');
            card.className = 'media-card';
            card.onclick = () => openPlayer(m);
            const thumb = document.createElement('div');
            thumb.className = 'media-thumb';
            if (m.mime.startsWith('image/')) {
              const img = document.createElement('img');
              img.src = withPin(m.streamPath);
              img.loading = 'lazy';
              img.alt = m.name;
              thumb.appendChild(img);
            } else if (m.mime.startsWith('video/')) {
              thumb.textContent = '▶';
            } else {
              thumb.textContent = '♪';
            }
            const tag = document.createElement('span');
            tag.className = 'media-tag';
            tag.textContent = m.mime.startsWith('video/') ? 'VIDEO' : (m.mime.startsWith('audio/') ? 'AUDIO' : 'PHOTO');
            thumb.appendChild(tag);
            const cap = document.createElement('div');
            cap.className = 'media-caption';
            const title = document.createElement('div');
            title.className = 'media-title';
            title.textContent = m.name;
            const meta = document.createElement('div');
            meta.className = 'file-meta';
            meta.textContent = formatBytes(m.size) + ' • ' + m.source;
            cap.appendChild(title); cap.appendChild(meta);
            card.appendChild(thumb); card.appendChild(cap);
            grid.appendChild(card);
          });
        }
      }

      const nres = await fetch('/api/notes', { headers: headers() });
      if (nres.ok) {
        const notes = await nres.json();
        document.getElementById('noteCount').textContent = notes.length + (notes.length === 1 ? ' note' : ' notes');
        const nl = document.getElementById('noteList');
        nl.innerHTML = '';
        notes.forEach(n => {
          const row = document.createElement('div');
          row.className = 'row';
          const box = document.createElement('div');
          box.className = 'file-info';
          const txt = document.createElement('div');
          txt.className = 'note-text';
          txt.textContent = n.content;
          const meta = document.createElement('div');
          meta.className = 'file-meta';
          meta.textContent = (n.sender || 'LAN');
          box.appendChild(txt); box.appendChild(meta);
          const btn = document.createElement('button');
          btn.className = 'ghost';
          btn.textContent = 'Copy';
          btn.onclick = () => { navigator.clipboard.writeText(n.content); btn.textContent = 'Copied'; setTimeout(()=>btn.textContent='Copy',1200); };
          row.appendChild(box); row.appendChild(btn);
          nl.appendChild(row);
        });
      }
    }
    async function uploadFiles(fileList) {
      if (!fileList || !fileList.length) return;
      const bar = document.getElementById('uploadBar');
      const fill = document.getElementById('uploadFill');
      const status = document.getElementById('uploadStatus');
      bar.classList.remove('hidden');
      for (let i = 0; i < fileList.length; i++) {
        const f = fileList[i];
        status.textContent = 'Uploading ' + f.name + ' (' + (i + 1) + '/' + fileList.length + ')…';
        fill.style.width = '0%';
        await new Promise((resolve) => {
          const xhr = new XMLHttpRequest();
          xhr.open('POST', '/api/upload');
          if (pin) xhr.setRequestHeader('X-Share-Pin', pin);
          xhr.setRequestHeader('X-Filename', encodeURIComponent(f.name));
          xhr.setRequestHeader('Content-Type', f.type || 'application/octet-stream');
          xhr.upload.onprogress = e => { if (e.lengthComputable) fill.style.width = Math.round(e.loaded / e.total * 100) + '%'; };
          xhr.onload = () => resolve();
          xhr.onerror = () => { status.textContent = 'Upload failed for ' + f.name; resolve(); };
          xhr.send(f);
        });
      }
      status.textContent = 'Sent ' + fileList.length + ' file(s) to phone.';
      setTimeout(() => { bar.classList.add('hidden'); fill.style.width = '0%'; }, 1500);
      document.getElementById('picker').value = '';
      await refreshAll();
    }
    async function sendNote() {
      const input = document.getElementById('noteInput');
      const text = input.value.trim();
      if (!text) return;
      const res = await fetch('/api/notes', {
        method: 'POST',
        headers: headers({ 'Content-Type': 'text/plain; charset=utf-8' }),
        body: text
      });
      if (res.ok) {
        input.value = '';
        document.getElementById('noteStatus').textContent = 'Note sent.';
        setTimeout(() => document.getElementById('noteStatus').textContent = '', 1800);
        await refreshAll();
      } else {
        document.getElementById('noteStatus').textContent = 'Failed to send note.';
      }
    }
    const dz = document.getElementById('dropZone');
    dz.addEventListener('dragover', e => { e.preventDefault(); dz.classList.add('over'); });
    dz.addEventListener('dragleave', () => dz.classList.remove('over'));
    dz.addEventListener('drop', e => { e.preventDefault(); dz.classList.remove('over'); uploadFiles(e.dataTransfer.files); });
    document.getElementById('pinField').addEventListener('keydown', e => { if (e.key === 'Enter') submitPin(); });
    document.addEventListener('keydown', e => { if (e.key === 'Escape') closePlayer(); });
    if (REQUIRES_PIN && !pin) showGate('');
    else refreshAll();
  </script>
</body>
</html>
        """.trimIndent()
    }
}
