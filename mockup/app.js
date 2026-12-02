/* Tandem mockup behaviour. Static sample data, no network. */
(() => {
  "use strict";
  const $ = (s, r = document) => r.querySelector(s);
  const $$ = (s, r = document) => Array.from(r.querySelectorAll(s));
  const icon = (id, cls = "ico") => `<svg class="${cls}" aria-hidden="true"><use href="#i-${id}"/></svg>`;
  const esc = (s) => String(s).replace(/[&<>"]/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" })[c]);

  /* ---------- toast ---------- */
  let toastTimer;
  function toast(msg) {
    const t = $("#toast");
    t.textContent = msg;
    t.classList.add("show");
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => t.classList.remove("show"), 2400);
  }

  /* ---------- data ---------- */
  const devices = [
    { id: "studio", name: "studio-thinkpad", type: "laptop", os: "Linux · KDE Plasma", paired: true, reachable: true },
    { id: "office", name: "office-desktop", type: "desktop", os: "Windows 11", paired: true, reachable: false, guest: { ends: "today at 18:00", scopes: "Share and Clipboard", key: "1 day" } },
    { id: "lab", name: "lab-desktop", type: "desktop", os: "Linux", paired: false, reachable: true, wants: true },
    { id: "mac", name: "mac-mini", type: "desktop", os: "macOS", paired: false, reachable: true },
    { id: "tab", name: "Pixel Tablet", type: "tablet", os: "Android", paired: false, reachable: false },
  ];
  let active = "studio";
  let selectedDev = "studio";

  const transfers = [
    { id: "t1", name: "lecture-notes.pdf", kind: "file", dir: "to", size: "2.4 MB", progress: 0.62, time: "now" },
    { id: "t2", name: "IMG_2041.jpg", kind: "image", dir: "to", size: "3.1 MB", time: "09:41" },
    { id: "t3", name: "invoice-march.pdf", kind: "file", dir: "from", size: "412 KB", time: "09:12", open: true },
    { id: "t4", name: "Meeting moved to 4 pm, room B", kind: "text", dir: "from", time: "09:05" },
    { id: "t5", name: "kde.org/announcements", kind: "link", dir: "from", time: "08:55" },
    { id: "t6", name: "github.com/KDE/kdeconnect-kde", kind: "link", dir: "to", time: "08:40" },
    { id: "t7", name: "Fedora-KDE-41.iso", kind: "file", dir: "from", size: "2.6 GB", time: "08:30", status: "Failed" },
    { id: "t8", name: "holiday-clip.mp4", kind: "video", dir: "to", size: "184 MB", time: "Yesterday", status: "Cancelled" },
  ];

  const clips = [
    { id: "c1", text: "ssh deploy@10.0.0.14", src: "laptop", time: "10:02", mono: true },
    { id: "c2", text: "Cafe Lumen, Rue Oberkampf, Paris", src: "phone", time: "09:58" },
    { id: "c3", text: "screenshot-0412.png", src: "laptop", time: "09:40", file: true },
    { id: "c4", text: "https://maps.app.goo.gl/q8Rz2", src: "phone", time: "09:15" },
    { id: "c5", text: "git rebase -i HEAD~3", src: "laptop", time: "Yesterday", mono: true },
    { id: "c6", text: "Order #4471 ships Thursday", src: "phone", time: "Yesterday" },
  ];
  let clipFilter = "all";

  const apps = [
    { id: "a1", name: "Signal", cat: "Messaging", on: true, note: "Reply from laptop" },
    { id: "a2", name: "WhatsApp", cat: "Messaging", on: true, note: "Reply from laptop" },
    { id: "a3", name: "Telegram", cat: "Messaging", on: false, note: "Hidden" },
    { id: "a4", name: "Slack", cat: "Work", on: true, note: "Sync" },
    { id: "a5", name: "Gmail", cat: "Work", on: true, note: "Sync · actions work" },
    { id: "a6", name: "Calendar", cat: "Work", on: true, note: "Sync" },
    { id: "a7", name: "Amazon", cat: "Shopping", on: false, note: "Hidden" },
    { id: "a8", name: "Flipkart", cat: "Shopping", on: false, note: "Hidden" },
  ];
  let appCat = "all";

  const commands = [
    { id: "k1", name: "Lock screen", cmd: "loginctl lock-session", icon: "lock" },
    { id: "k2", name: "Suspend", cmd: "systemctl suspend", icon: "moon" },
    { id: "k3", name: "Back up home", cmd: "restic backup ~ --tag phone", icon: "archive", out: "using parent snapshot 9c2f1a7e\nFiles:   212 new,  48 changed, 91 204 unmodified\nAdded to the repository: 1.284 GiB\nsnapshot 4be0d913 saved" },
    { id: "k4", name: "Screenshot", cmd: "spectacle -b -n -o ~/Pictures/shot.png", icon: "camera" },
    { id: "k5", name: "Disk usage", cmd: "df -h /", icon: "gauge", out: "Filesystem      Size  Used Avail Use% Mounted on\n/dev/nvme0n1p3  476G  301G  171G  64% /" },
    { id: "k6", name: "Reboot", cmd: "systemctl reboot", icon: "restart", danger: true },
    { id: "k7", name: "Shut down", cmd: "systemctl poweroff", icon: "power", danger: true },
  ];

  const sinks = [
    { id: "s1", name: "Built-in Speakers", detail: "Analog stereo · default", vol: 64, muted: false, enabled: true },
    { id: "s2", name: "HDMI · Dell U2723QE", detail: "Digital stereo", vol: 40, muted: true, enabled: true },
    { id: "s3", name: "Jabra Evolve2 65", detail: "Bluetooth · not connected", vol: 80, muted: false, enabled: false },
  ];

  const players = {
    Firefox: { title: "Glasswork", artist: "Odessa Lane", dur: 252, pos: 73, vol: 62 },
    VLC: { title: "Harbour Lights (live)", artist: "The Low Tide Club", dur: 318, pos: 12, vol: 80 },
  };
  let player = "Firefox";
  let playing = true;

  let folders = ["DCIM", "Download", "Documents"];
  const folderCandidates = ["Pictures", "Music", "Movies", "Recordings"];

  /* ---------- navigation ---------- */
  function go(screen, opts = {}) {
    $$(".screen").forEach((s) => s.classList.toggle("is-active", s.id === "s-" + screen));
    $$("[data-go]").forEach((b) => {
      if (b.classList.contains("railbtn") || b.classList.contains("navbtn")) {
        const cur = b.dataset.go === screen || (screen === "setup" && b.dataset.go === "devices");
        if (cur) b.setAttribute("aria-current", "page");
        else b.removeAttribute("aria-current");
      }
    });
    if (opts.sub) setCtab(opts.sub);
    if (opts.scroll) {
      requestAnimationFrame(() => $("#" + opts.scroll)?.scrollIntoView({ behavior: "smooth", block: "start" }));
    } else {
      window.scrollTo({ top: 0 });
    }
    try { history.replaceState(null, "", "#" + screen + (opts.sub ? "/" + opts.sub : "")); } catch (e) { /* file:// may refuse */ }
  }
  document.addEventListener("click", (e) => {
    const g = e.target.closest("[data-go]");
    if (g) {
      go(g.dataset.go, { sub: g.dataset.sub, scroll: g.dataset.scroll });
      return;
    }
    const o = e.target.closest("[data-open]");
    if (o) openSheet(o.dataset.open);
    const c = e.target.closest("[data-close]");
    if (c) closeSheet(c.closest(".scrim"));
    const t = e.target.closest("[data-toast]");
    if (t) toast(t.dataset.toast);
    const d = e.target.closest("[data-dismiss]");
    if (d) {
      $("#" + d.dataset.dismiss).remove();
      toast("Permission granted");
    }
  });

  /* ---------- sheets ---------- */
  let lastFocus;
  function openSheet(id) {
    lastFocus = document.activeElement;
    const s = $("#" + id);
    s.classList.add("open");
    const sheet = s.querySelector(".sheet");
    if (sheet && !sheet.hasAttribute("tabindex")) sheet.setAttribute("tabindex", "-1");
    const fine = matchMedia("(pointer: fine)").matches;
    setTimeout(() => (fine ? s.querySelector("button:not([disabled]):not(.grab), input") : sheet)?.focus(), 30);
  }
  function closeSheet(s) {
    if (!s) return;
    s.classList.remove("open");
    lastFocus?.focus?.();
  }
  $$(".scrim").forEach((s) => s.addEventListener("click", (e) => { if (e.target === s) closeSheet(s); }));

  /* Sheet drag: track 1:1 while the finger is down, then let the CSS drawer curve finish.
     Dismiss on distance (> 35% of height) or a fast flick (> 0.5 px/ms). Rubber-band upward. */
  const reduce = matchMedia("(prefers-reduced-motion: reduce)");
  $$(".scrim").forEach((scrim) => {
    const sheet = scrim.querySelector(".sheet");
    const grab = sheet.querySelector(".grab");
    let y0 = null;
    let dy = 0;
    let lastY = 0;
    let lastT = 0;
    let vel = 0;
    let moved = false;
    grab.addEventListener("click", () => { if (!moved) closeSheet(scrim); });
    grab.addEventListener("pointerdown", (e) => {
      grab.setPointerCapture(e.pointerId);
      y0 = e.clientY; dy = 0; vel = 0; moved = false;
      lastY = e.clientY; lastT = e.timeStamp;
      scrim.classList.add("dragging");
    });
    grab.addEventListener("pointermove", (e) => {
      if (y0 == null) return;
      const raw = e.clientY - y0;
      dy = raw < 0 ? raw * 0.2 : raw; // rubber-band past the open position
      if (Math.abs(raw) > 4) moved = true;
      const dt = e.timeStamp - lastT;
      if (dt > 0) vel = (e.clientY - lastY) / dt;
      lastY = e.clientY; lastT = e.timeStamp;
      sheet.style.transform = `translateY(${dy}px)`;
      scrim.style.setProperty("--sheet-progress", String(Math.max(0, 1 - dy / sheet.offsetHeight)));
    });
    const end = () => {
      if (y0 == null) return;
      y0 = null;
      scrim.classList.toggle("dragging", false);
      const dismiss = dy > sheet.offsetHeight * 0.35 || vel > 0.5;
      sheet.style.transform = "";
      scrim.style.setProperty("--sheet-progress", "");
      if (dismiss) closeSheet(scrim);
    };
    grab.addEventListener("pointerup", end);
    grab.addEventListener("pointercancel", end);
  });
  document.addEventListener("keydown", (e) => {
    if (e.key === "Escape") $$(".scrim.open").forEach(closeSheet);
  });

  /* ---------- switches ---------- */
  document.addEventListener("click", (e) => {
    const sw = e.target.closest(".switch");
    if (!sw) return;
    const on = sw.getAttribute("aria-checked") !== "true";
    sw.setAttribute("aria-checked", String(on));
    if (sw.dataset.toggle === "storage") $("#storageBody").style.opacity = on ? "1" : "0.4";
    if (sw.dataset.toggle === "autosync") toast(on ? "Clipboard syncs both ways" : "Clipboard sync off");
    if (sw.dataset.toggle === "notif") $("#appList").style.opacity = on ? "1" : "0.4";
    if (sw.dataset.app) {
      const a = apps.find((x) => x.id === sw.dataset.app);
      a.on = on;
      a.note = on ? "Sync" : "Hidden";
      renderApps();
    }
  });

  /* ---------- online state ---------- */
  function setActive(id) {
    active = id;
    const dev = devices.find((d) => d.id === id);
    document.body.dataset.online = String(!!dev.reachable);
    $$("[data-bind=devName]").forEach((n) => (n.textContent = dev.name));
    $$(".needs-online").forEach((b) => (b.disabled = !dev.reachable));
    $("#offlineBtn").setAttribute("aria-pressed", String(!dev.reachable));
    $("#mediaEmpty").classList.toggle("hidden", !!dev.reachable);
    $("#deviceSelect").value = id;
  }
  function renderSelect() {
    $("#deviceSelect").innerHTML = devices.filter((d) => d.paired).map((d) => `<option value="${d.id}">${esc(d.name)}</option>`).join("");
    $("#deviceSelect").value = active;
  }
  $("#deviceSelect").addEventListener("change", (e) => setActive(e.target.value));
  $("#offlineBtn").addEventListener("click", () => setActive(active === "office" ? "studio" : "office"));
  $("#emptyBtn").addEventListener("click", (e) => {
    const on = document.body.dataset.empty !== "true";
    document.body.dataset.empty = String(on);
    e.currentTarget.setAttribute("aria-pressed", String(on));
    if (on) go("devices");
  });
  $("#themeBtn").addEventListener("click", () => {
    const root = document.documentElement;
    const dark = root.dataset.theme ? root.dataset.theme === "dark" : matchMedia("(prefers-color-scheme: dark)").matches;
    root.dataset.theme = dark ? "light" : "dark";
  });

  /* ---------- laptop overview ---------- */
  let locked = false;
  $("#lockBtn").addEventListener("click", () => {
    locked = true;
    $("#lockValue").innerHTML = '<span class="live-only">Locked</span><span class="off-only">—</span>';
    $("#lockSub").innerHTML = '<span class="live-only">Laptop locked from this phone</span><span class="off-only">Not connected</span>';
    const b = $("#lockBtn");
    b.classList.add("is-on");
    b.querySelector("span").textContent = "Locked";
    toast("Laptop locked");
  });
  let ringing = false;
  $("#ringBtn").addEventListener("click", () => {
    ringing = !ringing;
    const b = $("#ringBtn");
    b.classList.toggle("is-on", ringing);
    b.querySelector("span").textContent = ringing ? "Ringing" : "Ring laptop";
    toast(ringing ? "Laptop is ringing" : "Stopped ringing the laptop");
  });
  $("#pingBtn").addEventListener("click", () => toast("Ping sent to " + devices.find((d) => d.id === active).name));

  /* ---------- transfers ---------- */
  const kindIcon = { file: "file", image: "image", video: "video", link: "link", text: "text" };
  function transferLine(t) {
    if (t.status) return `${t.dir === "to" ? "To laptop" : "From laptop"} · ${t.status}`;
    if (t.progress != null) return `${t.dir === "to" ? "To laptop" : "From laptop"} · ${t.size} · ${Math.round(t.progress * 100)}%`;
    if (t.kind === "link") return t.dir === "to" ? "To laptop · link sent" : "From laptop · opened";
    if (t.kind === "text") return "From laptop · text";
    return t.dir === "to" ? `Sent to laptop · ${t.size}` : `Received · ${t.size}`;
  }
  function transferEnd(t) {
    if (t.progress != null) return `<button class="iconbtn" data-cancel="${t.id}" aria-label="Cancel transfer">${icon("x")}</button>`;
    if (t.status === "Failed") return `<span class="tag tag-danger">Failed</span>`;
    if (t.status === "Cancelled") return `<span class="tag">Cancelled</span>`;
    if (t.kind === "text") return `<button class="btn btn-sm" data-copy="${esc(t.name)}">${icon("copy", "ico ico-sm")}Copy</button>`;
    if (t.dir === "from") return `<button class="btn btn-sm" data-toast="Opening ${esc(t.name)}">Open</button>`;
    return `<span class="note">${t.time}</span>`;
  }
  function renderTransfers() {
    $("#transferList").innerHTML = transfers.map((t) => `
      <li class="item">
        <span class="glyph">${icon(kindIcon[t.kind])}</span>
        <div class="grow">
          <div class="t">${esc(t.name)}</div>
          <div class="d">${transferLine(t)}</div>
          ${t.progress != null ? `<div class="progress"><span style="transform:scaleX(${t.progress})"></span></div>` : ""}
        </div>
        <div class="end">${transferEnd(t)}</div>
      </li>`).join("");
    $("#todayList").innerHTML = transfers.filter((t) => t.time !== "Yesterday").slice(0, 5).map((t) => `
      <li class="item">
        <span class="glyph">${icon(kindIcon[t.kind])}</span>
        <div class="grow"><div class="t">${esc(t.name)}</div><div class="d">${transferLine(t)}</div></div>
        <span class="note">${t.time}</span>
      </li>`).join("");
  }
  document.addEventListener("click", (e) => {
    const c = e.target.closest("[data-cancel]");
    if (c) {
      const t = transfers.find((x) => x.id === c.dataset.cancel);
      delete t.progress;
      t.status = "Cancelled";
      renderTransfers();
      toast("Transfer cancelled");
    }
    const cp = e.target.closest("[data-copy]");
    if (cp) toast("Copied to clipboard");
  });
  setInterval(() => {
    let changed = false;
    transfers.forEach((t) => {
      if (t.progress != null) {
        t.progress = Math.min(1, t.progress + 0.04);
        if (t.progress >= 1) { delete t.progress; t.time = "now"; }
        changed = true;
      }
    });
    if (changed) renderTransfers();
  }, 700);

  let fileN = 0;
  const sampleFiles = [["boarding-pass.pdf", "file", "180 KB"], ["IMG_2058.jpg", "image", "4.2 MB"], ["site-visit.mp4", "video", "62 MB"]];
  $("#pickFiles").addEventListener("click", () => {
    const [name, kind, size] = sampleFiles[fileN++ % sampleFiles.length];
    transfers.unshift({ id: "n" + Date.now(), name, kind, dir: "to", size, progress: 0.05, time: "now" });
    renderTransfers();
    toast("Sending " + name);
  });
  $("#linkForm").addEventListener("submit", (e) => {
    e.preventDefault();
    const v = $("#linkInput").value.trim();
    let ok = false;
    try { const u = new URL(v); ok = u.protocol === "http:" || u.protocol === "https:"; } catch (err) { ok = false; }
    if (!ok) {
      $("#linkErr").textContent = "Enter a link to send";
      $("#linkInput").focus();
      return;
    }
    $("#linkErr").textContent = "";
    transfers.unshift({ id: "l" + Date.now(), name: v.replace(/^https?:\/\//, ""), kind: "link", dir: "to", time: "now" });
    renderTransfers();
    $("#linkInput").value = "";
    toast("Link sent to laptop");
  });

  /* ---------- storage ---------- */
  function renderFolders() {
    $("#folderChips").innerHTML = folders.map((f) => `<span class="chip">${icon("folder", "ico ico-sm")}${esc(f)}<button class="iconbtn" style="width:28px;height:28px;margin-right:-8px" data-unshare="${esc(f)}" aria-label="Stop sharing ${esc(f)}">${icon("x", "ico ico-sm")}</button></span>`).join("");
    const left = folderCandidates.filter((f) => !folders.includes(f));
    $("#addFolderMenu").innerHTML = left.length
      ? left.map((f) => `<button class="chip" data-share-folder="${esc(f)}">${icon("plus", "ico ico-sm")}${esc(f)}</button>`).join("")
      : `<span class="note">There are no more folders to share.</span>`;
  }
  $("#addFolderBtn").addEventListener("click", (e) => {
    const m = $("#addFolderMenu");
    m.classList.toggle("hidden");
    e.currentTarget.setAttribute("aria-expanded", String(!m.classList.contains("hidden")));
  });
  document.addEventListener("click", (e) => {
    const u = e.target.closest("[data-unshare]");
    if (u) { folders = folders.filter((f) => f !== u.dataset.unshare); renderFolders(); toast("Stopped sharing " + u.dataset.unshare); }
    const a = e.target.closest("[data-share-folder]");
    if (a) { folders.push(a.dataset.shareFolder); renderFolders(); toast("Sharing " + a.dataset.shareFolder); }
  });
  $("#grantFiles").addEventListener("click", () => { $("#filesBanner").remove(); toast("All files access allowed"); });

  /* ---------- clipboard ---------- */
  function renderClips() {
    const q = $("#clipSearch").value.trim().toLowerCase();
    const list = clips.filter((c) => (clipFilter === "all" || c.src === clipFilter) && (!q || c.text.toLowerCase().includes(q)));
    $("#clipList").innerHTML = list.length ? list.map((c) => `
      <li class="item">
        <span class="glyph">${icon(c.file ? "image" : c.src === "laptop" ? "laptop" : "phone")}</span>
        <div class="grow">
          <div class="t ${c.mono ? "mono" : ""}" style="${c.mono ? "font-weight:500" : ""}">${esc(c.text)}</div>
          <div class="d">${c.src === "laptop" ? "From laptop" : "From phone"}${c.file ? " · file, put on the phone clipboard" : ""} · ${c.time}</div>
        </div>
        <button class="iconbtn" data-copyclip="${c.id}" aria-label="Copy ${esc(c.text)}">${icon("copy")}</button>
      </li>`).join("")
      : `<li class="empty"><strong>No matches</strong>Nothing in the history matches “${esc(q)}”. Clear the search or pick All.</li>`;
  }
  $("#clipSearch").addEventListener("input", renderClips);
  $$("[data-clipf]").forEach((b) => b.addEventListener("click", () => {
    clipFilter = b.dataset.clipf;
    $$("[data-clipf]").forEach((x) => x.setAttribute("aria-selected", String(x === b)));
    renderClips();
  }));
  document.addEventListener("click", (e) => {
    const b = e.target.closest("[data-copyclip]");
    if (!b) return;
    toast("Copied");
    b.innerHTML = icon("check");
    b.classList.add("is-copied");
    setTimeout(() => { b.innerHTML = icon("copy"); b.classList.toggle("is-copied", false); }, 1200);
  });
  $("#sendClip").addEventListener("click", () => toast("Clipboard sent to studio-thinkpad"));
  $("#qsClip").addEventListener("click", () => toast("Clipboard sent to studio-thinkpad"));

  /* ---------- share sheet ---------- */
  const shareText = { files: "From Photos: 3 files · 8.2 MB", text: "From Notes: “Gate code 4471, second floor”", link: "From Chrome: news.ycombinator.com/item?id=4211" };
  $$("[data-share]").forEach((b) => b.addEventListener("click", () => {
    $$("[data-share]").forEach((x) => x.setAttribute("aria-selected", String(x === b)));
    $("#shareWhat").textContent = shareText[b.dataset.share];
  }));
  document.addEventListener("click", (e) => {
    const b = e.target.closest("[data-share-to]");
    if (!b || b.disabled) return;
    const what = $("[data-share][aria-selected=true]").textContent;
    closeSheet($("#shareSheet"));
    toast(`Sending ${what.toLowerCase()} to ${b.dataset.shareTo}`);
  });

  /* ---------- notification apps ---------- */
  function renderApps() {
    const list = apps.filter((a) => appCat === "all" || a.cat === appCat);
    $("#appCount").textContent = `${apps.filter((a) => a.on).length} of ${apps.length} on`;
    $("#appList").innerHTML = list.map((a) => `
      <li class="item">
        <span class="glyph">${esc(a.name[0])}</span>
        <button class="grow appopen" data-appopen="${a.id}" aria-label="${esc(a.name)}: change when it reaches the laptop"><span class="t" style="display:block">${esc(a.name)}</span><span class="d" style="display:block">${a.cat} · ${esc(a.note)}</span></button>
        <button class="switch" role="switch" aria-checked="${a.on}" aria-label="${esc(a.name)} notifications on laptop" data-app="${a.id}"></button>
      </li>`).join("");
  }
  $$("[data-cat]").forEach((b) => b.addEventListener("click", () => {
    appCat = b.dataset.cat;
    $$("[data-cat]").forEach((x) => x.setAttribute("aria-pressed", String(x === b)));
    renderApps();
  }));
  $$("[data-mtab]").forEach((b) => b.addEventListener("click", () => {
    $$("[data-mtab]").forEach((x) => x.setAttribute("aria-selected", String(x === b)));
    ["notif", "calls", "otp"].forEach((id) => $("#m-" + id).classList.toggle("hidden", b.dataset.mtab !== id));
    try { history.replaceState(null, "", "#mirror/" + b.dataset.mtab); } catch (e) { /* file:// */ }
  }));
  $("#replyForm").addEventListener("submit", (e) => {
    e.preventDefault();
    const v = $("#replyInput").value.trim();
    if (!v) { $("#replyInput").focus(); return; }
    $("#replyInput").value = "";
    toast("Reply sent through Signal on the phone");
  });
  $("#deskDismiss").addEventListener("click", () => { $("#deskNotif").classList.add("hidden"); $("#deskGone").classList.remove("hidden"); });
  $("#deskRestore").addEventListener("click", () => { $("#deskGone").classList.add("hidden"); $("#deskNotif").classList.remove("hidden"); });
  $$("[data-call]").forEach((b) => b.addEventListener("click", () => {
    $$("[data-call]").forEach((x) => x.setAttribute("aria-pressed", String(x === b)));
    $("#callState").textContent = b.dataset.call;
    $("#muteRinger").classList.toggle("hidden", b.dataset.call !== "Incoming call");
  }));
  $("#muteRinger").addEventListener("click", () => toast("Ringer muted on the phone"));

  /* ---------- control tabs ---------- */
  function setCtab(id) {
    $$("[data-ctab]").forEach((x) => x.setAttribute("aria-selected", String(x.dataset.ctab === id)));
    $$(".ctab").forEach((p) => p.classList.toggle("hidden", p.id !== "c-" + id));
    presenterActive = id === "presenter";
  }
  $$("[data-ctab]").forEach((b) => b.addEventListener("click", () => {
    setCtab(b.dataset.ctab);
    try { history.replaceState(null, "", "#control/" + b.dataset.ctab); } catch (e) { /* file:// */ }
  }));

  /* ---------- trackpad ---------- */
  const pad = $("#pad");
  const touch = $("#touch");
  const readout = $("#padReadout");
  let pts = new Map();
  let lastTap = 0;
  let holdTimer = null;
  let holding = false;
  let moved = 0;
  let downAt = 0;
  const speed = () => +$("#speed").value / 5;
  function padPos(e) {
    const r = pad.getBoundingClientRect();
    return { x: e.clientX - r.left, y: e.clientY - r.top };
  }
  pad.addEventListener("pointerdown", (e) => {
    if (document.body.dataset.online === "false") return;
    pad.setPointerCapture(e.pointerId);
    const p = padPos(e);
    pts.set(e.pointerId, p);
    touch.style.left = p.x + "px";
    touch.style.top = p.y + "px";
    touch.classList.add("on");
    moved = 0;
    downAt = performance.now();
    clearTimeout(holdTimer);
    if (pts.size === 1) {
      holdTimer = setTimeout(() => {
        if (moved < 6) { holding = true; touch.classList.add("hold"); readout.textContent = "Left button held · drag"; }
      }, 500);
    }
  });
  pad.addEventListener("pointermove", (e) => {
    if (!pts.has(e.pointerId)) return;
    const p = padPos(e);
    const prev = pts.get(e.pointerId);
    const dx = (p.x - prev.x) * speed();
    const dy = (p.y - prev.y) * speed();
    moved += Math.abs(p.x - prev.x) + Math.abs(p.y - prev.y);
    pts.set(e.pointerId, p);
    touch.style.left = p.x + "px";
    touch.style.top = p.y + "px";
    if (pts.size >= 2) readout.textContent = `Scroll ${dy > 0 ? "down" : "up"} ${Math.abs(dy).toFixed(0)}`;
    else readout.textContent = `${holding ? "Drag" : "Move"} ${dx.toFixed(0)}, ${dy.toFixed(0)}`;
  });
  function padUp(e) {
    if (!pts.has(e.pointerId)) return;
    pts.delete(e.pointerId);
    clearTimeout(holdTimer);
    if (pts.size) return;
    touch.classList.remove("on", "hold");
    if (holding) { holding = false; readout.textContent = "Released"; return; }
    if (moved < 6 && performance.now() - downAt < 300) {
      const now = performance.now();
      if (now - lastTap < 320) { readout.textContent = "Double-click"; lastTap = 0; }
      else { readout.textContent = "Left click"; lastTap = now; }
    }
  }
  pad.addEventListener("pointerup", padUp);
  pad.addEventListener("pointercancel", padUp);
  pad.addEventListener("wheel", (e) => {
    e.preventDefault();
    readout.textContent = `Scroll ${e.deltaY > 0 ? "down" : "up"} ${Math.abs(e.deltaY * speed()).toFixed(0)}`;
  }, { passive: false });
  $$("[data-click]").forEach((b) => b.addEventListener("click", () => { readout.textContent = b.dataset.click + " click"; }));
  $("#speed").addEventListener("input", (e) => ($("#speedVal").textContent = e.target.value));

  /* ---------- keyboard ---------- */
  const keyList = [["Esc", "Escape"], ["Tab", "Tab"], ["Enter", "Enter"], ["Bksp", "Backspace"], ["Del", "Delete"], ["Home", "Home"], ["End", "End"], ["PgUp", "Page up"], ["PgDn", "Page down"], ["←", "Arrow left"], ["↑", "Arrow up"], ["↓", "Arrow down"], ["→", "Arrow right"]];
  $("#keys").innerHTML = keyList.map(([l, d]) => `<button class="key" data-key="${d}" aria-label="${d}">${l}</button>`).join("");
  const heldMods = () => $$("[data-mod][aria-pressed=true]").map((b) => b.dataset.mod);
  function resetMods() { $$("[data-mod]").forEach((b) => b.setAttribute("aria-pressed", "false")); }
  $$("[data-mod]").forEach((b) => b.addEventListener("click", () => b.setAttribute("aria-pressed", String(b.getAttribute("aria-pressed") !== "true"))));
  function logKey(s) { $("#keyLog").textContent = "Sent: " + s; }
  $("#keys").addEventListener("click", (e) => {
    const k = e.target.closest("[data-key]");
    if (!k) return;
    const m = heldMods();
    logKey([...m, k.dataset.key].join("+"));
    resetMods();
  });
  $("#sendText").addEventListener("click", () => {
    const v = $("#typeInput").value;
    if (!v) { $("#typeInput").focus(); return; }
    const m = heldMods();
    logKey(m.length ? [...m, v[0]].join("+") : `“${v.replace(/\n/g, "⏎")}”`);
    $("#typeInput").value = "";
    resetMods();
  });

  /* ---------- media ---------- */
  const fmt = (s) => `${Math.floor(s / 60)}:${String(Math.floor(s % 60)).padStart(2, "0")}`;
  function renderPlayers() {
    $("#players").innerHTML = Object.keys(players).map((n) => `<button class="chip" aria-pressed="${n === player}" data-player="${n}">${n}</button>`).join("");
  }
  function renderMedia() {
    const p = players[player];
    $$(".np-title").forEach((n) => (n.textContent = p.title));
    $$(".np-artist").forEach((n) => (n.textContent = p.artist));
    $("#mSource").textContent = `${player} · ${playing ? "playing" : "paused"} on laptop`;
    ["#seek", "#seek2"].forEach((s) => { $(s).max = p.dur; $(s).value = p.pos; });
    $("#tNow").textContent = fmt(p.pos);
    $("#tDur").textContent = fmt(p.dur);
    $("#pvol").value = p.vol;
    $("#pvolVal").textContent = p.vol;
    $$(".np-toggle").forEach((b) => {
      b.innerHTML = icon(playing ? "pause" : "play");
      b.setAttribute("aria-label", playing ? "Pause" : "Play");
      if (b.classList.contains("playbtn")) b.setAttribute("aria-pressed", String(playing));
    });
  }
  document.addEventListener("click", (e) => {
    if (e.target.closest(".np-toggle")) { playing = !playing; renderMedia(); }
    const sk = e.target.closest("[data-skip]");
    if (sk) { players[player].pos = 0; toast(sk.dataset.skip === "1" ? "Next track" : "Previous track"); renderMedia(); }
    const pl = e.target.closest("[data-player]");
    if (pl) { player = pl.dataset.player; renderPlayers(); renderMedia(); }
  });
  ["#seek", "#seek2"].forEach((s) => $(s).addEventListener("input", (e) => { players[player].pos = +e.target.value; renderMedia(); }));
  $("#pvol").addEventListener("input", (e) => { players[player].vol = +e.target.value; $("#pvolVal").textContent = e.target.value; });
  setInterval(() => {
    if (!playing) return;
    const p = players[player];
    p.pos = p.pos + 1 >= p.dur ? 0 : p.pos + 1;
    if (document.activeElement?.type !== "range") renderMedia();
  }, 1000);

  /* ---------- presenter ---------- */
  let presenterActive = false;
  let slide = 1;
  let showing = false;
  let tSec = 0;
  const showSlide = () => {
    $("#slideNum").textContent = "Slide " + slide;
    $("#slideState").textContent = showing ? "Slideshow running on laptop" : "Slideshow not started";
  };
  $("#showStart").addEventListener("click", () => { showing = true; slide = 1; showSlide(); toast("F5 sent · slideshow started"); });
  $("#showEnd").addEventListener("click", () => { showing = false; showSlide(); toast("Esc sent · slideshow ended"); });
  const step = (d) => { slide = Math.max(1, slide + d); showSlide(); };
  $("#slidePrev").addEventListener("click", () => step(-1));
  $("#slideNext").addEventListener("click", () => step(1));
  document.addEventListener("keydown", (e) => {
    if (!presenterActive || !$("#s-control").classList.contains("is-active")) return;
    if (e.target.matches("input, textarea")) return;
    if (e.key === "ArrowDown") { e.preventDefault(); step(1); }
    if (e.key === "ArrowUp") { e.preventDefault(); step(-1); }
  });
  setInterval(() => { if (showing) { tSec++; $("#timer").textContent = fmt(tSec).padStart(5, "0"); } }, 1000);
  $("#timerReset").addEventListener("click", () => { tSec = 0; $("#timer").textContent = "00:00"; });
  const aim = $("#aimpad");
  const laser = $("#laser");
  let aimOn = false;
  let lx = 0.5;
  let ly = 0.5;
  let ap = null;
  function laserAt() { laser.style.left = lx * 100 + "%"; laser.style.top = ly * 100 + "%"; }
  aim.addEventListener("pointerdown", (e) => {
    aim.setPointerCapture(e.pointerId);
    aimOn = true; ap = { x: e.clientX, y: e.clientY };
    aim.classList.add("on"); laser.classList.add("on"); laserAt();
    aim.querySelector("strong").textContent = "Pointing";
  });
  aim.addEventListener("pointermove", (e) => {
    if (!aimOn) return;
    const r = aim.getBoundingClientRect();
    lx = Math.min(1, Math.max(0, lx + (e.clientX - ap.x) / r.width));
    ly = Math.min(1, Math.max(0, ly + (e.clientY - ap.y) / r.height));
    ap = { x: e.clientX, y: e.clientY };
    laserAt();
  });
  const aimEnd = () => { aimOn = false; aim.classList.remove("on"); laser.classList.remove("on"); aim.querySelector("strong").textContent = "Hold for pointer"; };
  aim.addEventListener("keydown", (e) => {
    const map = { ArrowLeft: [-0.05, 0], ArrowRight: [0.05, 0], ArrowUp: [0, -0.05], ArrowDown: [0, 0.05] };
    if (!map[e.key]) return;
    e.preventDefault();
    e.stopPropagation();
    lx = Math.min(1, Math.max(0, lx + map[e.key][0]));
    ly = Math.min(1, Math.max(0, ly + map[e.key][1]));
    laser.classList.add("on"); laserAt();
  });
  aim.addEventListener("blur", () => laser.classList.remove("on"));
  aim.addEventListener("pointerup", aimEnd);
  aim.addEventListener("pointercancel", aimEnd);

  /* ---------- commands ---------- */
  function renderCommands() {
    $("#cmdList").innerHTML = commands.filter((c) => !c.hidden).map((c) => `
      <li><button class="item" data-cmd="${c.id}">
        <span class="glyph">${icon(c.icon)}</span>
        <span class="grow"><span class="t" style="display:block">${esc(c.name)}</span><span class="d mono" translate="no" style="display:block;font-size:12px">${esc(c.cmd)}</span></span>
        ${c.danger ? '<span class="tag tag-danger">Asks first</span>' : ""}
      </button></li>`).join("");
  }
  let pendingCmd = null;
  function runCmd(c) {
    toast(`${c.name} sent to laptop`);
    $("#cmdOut").textContent = c.out ? `$ ${c.cmd}\n${c.out}` : `$ ${c.cmd}\n(no output sent)`;
  }
  document.addEventListener("click", (e) => {
    const b = e.target.closest("[data-cmd]");
    if (!b) return;
    const c = commands.find((x) => x.id === b.dataset.cmd);
    if (c.danger) {
      pendingCmd = c;
      pendingAction = null;
      $("#confirmTitle").textContent = `Run “${c.name}”?`;
      $("#confirmBody").textContent = "This runs on your laptop and may close apps or lose unsaved work.";
      $("#confirmCmd").textContent = c.cmd;
      $("#confirmCmd").classList.remove("hidden");
      $("#confirmRun").textContent = "Run";
      openSheet("confirmSheet");
    } else runCmd(c);
  });
  let pendingAction = null;
  function confirmAction(title, body, label, fn) {
    pendingCmd = null;
    pendingAction = fn;
    $("#confirmTitle").textContent = title;
    $("#confirmBody").textContent = body;
    $("#confirmCmd").classList.add("hidden");
    $("#confirmRun").textContent = label;
    openSheet("confirmSheet");
  }
  $("#confirmRun").addEventListener("click", () => {
    closeSheet($("#confirmSheet"));
    if (pendingAction) { pendingAction(); pendingAction = null; }
    else if (pendingCmd) runCmd(pendingCmd);
  });
  $("#cmdRefresh").addEventListener("click", (e) => {
    const svg = e.currentTarget.querySelector("svg");
    svg.animate([{ transform: "rotate(0)" }, { transform: "rotate(360deg)" }], { duration: 500, easing: "ease-out" });
    toast(document.body.dataset.online === "true" ? `${commands.length} commands on studio-thinkpad` : "Not connected");
  });

  /* ---------- system volume ---------- */
  function renderSinks() {
    $("#sinks").innerHTML = sinks.map((s) => `
      <div class="row" style="${s.enabled ? "" : "opacity:.55"}">
        <button class="iconbtn" data-sinkmute="${s.id}" aria-pressed="${s.muted}" aria-label="${s.muted ? "Unmute" : "Mute"} ${esc(s.name)}" ${s.enabled ? "" : "disabled"}>${icon(s.muted ? "mute" : "vol")}</button>
        <div class="grow">
          <div class="t">${esc(s.name)} ${s.muted ? '<span class="tag">Muted</span>' : ""}</div>
          <div class="d">${esc(s.detail)}</div>
          <input type="range" name="sink-${s.id}" min="0" max="100" value="${s.vol}" aria-label="${esc(s.name)} volume" data-sinkvol="${s.id}" ${s.enabled ? "" : "disabled"}>
        </div>
        <span class="mono" style="font-size:12px;width:4ch;text-align:right">${s.vol}%</span>
      </div>`).join("");
  }
  document.addEventListener("click", (e) => {
    const m = e.target.closest("[data-sinkmute]");
    if (m) { const s = sinks.find((x) => x.id === m.dataset.sinkmute); s.muted = !s.muted; renderSinks(); }
  });
  document.addEventListener("change", (e) => {
    const v = e.target.closest("[data-sinkvol]");
    if (v) { sinks.find((x) => x.id === v.dataset.sinkvol).vol = +v.value; renderSinks(); }
  });

  /* ---------- devices ---------- */
  const typeIcon = { laptop: "laptop", desktop: "desktop", tablet: "tablet", phone: "phone" };
  const statusOf = (d) => (d.reachable && d.paired ? "Paired and reachable" : d.reachable ? "Reachable, not paired" : d.paired ? "Paired, not connected" : "Nearby");
  function devRow(d) {
    const tag = d.paired ? (d.reachable ? '<span class="tag tag-ok">Online</span>' : '<span class="tag">Offline</span>') : d.wants ? '<span class="tag tag-accent">Wants to pair</span>' : d.reachable ? '<span class="tag">Not paired</span>' : "";
    return `<li><button class="item" data-dev="${d.id}" aria-selected="${d.id === selectedDev}">
      <span class="glyph">${icon(typeIcon[d.type])}</span>
      <span class="grow"><span class="t" style="display:block">${esc(d.name)}</span><span class="d" style="display:block">${statusOf(d)} · ${esc(d.os)}</span></span>
      ${tag}</button></li>`;
  }
  function renderDevices() {
    $("#pairedList").innerHTML = devices.filter((d) => d.paired).map(devRow).join("");
    $("#nearbyList").innerHTML = devices.filter((d) => !d.paired).map(devRow).join("");
    $("#incoming").classList.toggle("hidden", !devices.find((d) => d.id === "lab" && d.wants));
    renderDetail();
  }
  const fp = "4F:9A:C2:17:6B:E0:3D:88:51:0C:A7:F4:92:1E:6D:3B:B8:05:EE:41:7A:C9:20:5F:D6:13:8E:74:AB:39:C0:62";
  function renderDetail() {
    const d = devices.find((x) => x.id === selectedDev);
    if (!d) { $("#devDetail").innerHTML = '<p class="note">Choose a device to see its details.</p>'; return; }
    let actions = "";
    if (d.paired && d.reachable) {
      actions = `<div class="btnrow">
        <button class="btn" data-devact="ping" data-feature="F28">${icon("ping")}Ping</button>
        <button class="btn" data-devact="clip">${icon("clip")}Send clipboard</button>
        <button class="btn" data-devact="ring">${icon("ring")}Ring laptop</button>
        <button class="btn btn-ghost btn-danger" data-devact="unpair" data-feature="F10">Unpair</button></div>`;
    } else if (d.paired) {
      actions = `<p class="note">Paired, but not on this network right now. It connects again when it shows up.</p>
        <div class="btnrow" style="margin-top:12px"><button class="btn btn-ghost btn-danger" data-devact="unpair">Unpair</button></div>`;
    } else if (d.reachable) {
      actions = d.wants
        ? `<button class="btn btn-primary" data-pair="${d.id}" data-incoming="1">Review pairing request</button>`
        : `<button class="btn btn-primary" data-pair="${d.id}" data-feature="F05">Pair</button>`;
    } else {
      actions = `<p class="note">Seen on this network, not reachable yet. Open KDE Connect on that device.</p>`;
    }
    const sec = d.paired && d.reachable ? `
      <h2 class="sec">Encryption</h2>
      <div class="desk" data-feature="F13 F14">
        <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap">${icon("shield")}<strong>End-to-end TLS 1.2</strong><span class="tag tag-ok">${icon("check", "ico ico-sm")}Verified</span></div>
        <div class="fp" style="margin-top:8px">${fp}</div>
        <p class="note" style="margin-top:8px">Matches the code on ${esc(d.name)}.</p>
      </div>` : "";
    const guest = d.paired ? `
      <h2 class="sec">Access</h2>
      <div class="row" style="padding:0;min-height:0" data-feature="F130">
        <span class="glyph">${icon("guest")}</span>
        <div class="grow"><div class="t">${d.guest ? `Guest pairing. Ends ${esc(d.guest.ends)}.` : "Full access, no end date."}</div>
          <div class="d">${d.guest && d.guest.scopes ? `Limited to ${esc(d.guest.scopes)}.` : d.guest ? "All features." : "Every feature both devices support."}</div></div>
        <button class="btn btn-sm" data-guest="${d.id}" data-feature="F129">Change</button>
      </div>` : "";
    $("#devDetail").innerHTML = `
      <div style="display:flex;gap:12px;align-items:center;margin-bottom:16px">
        <span class="glyph" style="width:48px;height:48px">${icon(typeIcon[d.type], "ico ico-lg")}</span>
        <div><h2 style="font-size:20px;font-weight:700">${esc(d.name)}</h2><div class="note">${statusOf(d)} · ${esc(d.os)}</div></div>
      </div>
      ${actions}${sec}${guest}`;
  }
  document.addEventListener("click", (e) => {
    const r = e.target.closest("[data-dev]");
    if (r) { selectedDev = r.dataset.dev; renderDevices(); if (innerWidth < 1000) $("#devDetail").scrollIntoView({ behavior: "smooth", block: "start" }); }
    const a = e.target.closest("[data-devact]");
    if (a) {
      const d = devices.find((x) => x.id === selectedDev);
      if (a.dataset.devact === "ping") toast("Ping sent to " + d.name);
      if (a.dataset.devact === "clip") toast("Clipboard sent to " + d.name);
      if (a.dataset.devact === "ring") toast(d.name + " is ringing");
      if (a.dataset.devact === "unpair") {
        confirmAction(`Unpair ${d.name}?`, "It stops syncing with this phone. To use it again, pair it and compare the code.", "Unpair", () => {
          d.paired = false;
          if (active === d.id) { const next = devices.find((x) => x.paired); if (next) setActive(next.id); }
          renderSelect(); renderDevices(); toast("Unpaired " + d.name);
        });
      }
    }
    const p = e.target.closest("[data-pair]");
    if (p) openPair(p.dataset.pair, !!p.dataset.incoming);
  });
  let pairTimer;
  function openPair(id, incoming) {
    const d = devices.find((x) => x.id === id);
    selectedDev = id;
    $("#pairTitle").textContent = (incoming ? "Pairing request from " : "Pair with ") + d.name;
    $("#pairMsg").textContent = incoming ? "Pairing request. Check that this code matches the other device:" : "Waiting for the other device. Its code should show:";
    $("#pairCode").textContent = incoming ? "K7Q2 M9XD" : "7DRW 3HPA";
    $("#pairFp").textContent = fp.split(":").reverse().join(":");
    $("#pairFoot").innerHTML = incoming
      ? '<button class="btn" id="pairReject">Reject</button><button class="btn btn-primary" id="pairAccept">Accept</button>'
      : '<button class="btn" data-close>Cancel</button>';
    openSheet("pairSheet");
    clearTimeout(pairTimer);
    const done = () => {
      d.paired = true; d.wants = false;
      closeSheet($("#pairSheet")); renderSelect(); renderDevices(); toast("Paired with " + d.name);
    };
    if (incoming) {
      $("#pairAccept").onclick = done;
      $("#pairReject").onclick = () => { d.wants = false; closeSheet($("#pairSheet")); renderDevices(); toast("Request from " + d.name + " rejected"); };
    } else {
      pairTimer = setTimeout(() => { if ($("#pairSheet").classList.contains("open")) done(); }, 3000);
    }
  }
  $("#refreshDevices").addEventListener("click", (e) => {
    e.currentTarget.querySelector("svg").animate([{ transform: "rotate(0)" }, { transform: "rotate(360deg)" }], { duration: 600, easing: "ease-out" });
    $("#scanNote").textContent = "Looking on this Wi‑Fi…";
    setTimeout(() => ($("#scanNote").textContent = "Updated just now"), 900);
  });

  /* ---------- setup steps ---------- */
  $$("[data-step]").forEach((b) => b.addEventListener("click", () => {
    b.closest(".step").classList.add("done");
    b.textContent = "Done";
    b.disabled = true;
  }));

  /* ---------- phone surfaces ---------- */
  document.addEventListener("click", (e) => {
    const n = e.target.closest("[data-notif-act]");
    if (!n) return;
    toast(n.dataset.notifAct);
    if (n.dataset.remove) {
      $("#" + n.dataset.remove)?.remove();
      const lab = devices.find((d) => d.id === "lab");
      if (n.dataset.notifAct.startsWith("Paired")) lab.paired = true;
      lab.wants = false;
      renderSelect(); renderDevices();
    }
  });

  /* ---------- find my phone ---------- */
  let findTick;
  function openFind() {
    const s = $("#findScreen");
    s.classList.add("open");
    let left = 180;
    $("#findLeft").textContent = fmt(left);
    clearInterval(findTick);
    findTick = setInterval(() => { left--; $("#findLeft").textContent = fmt(left); if (left <= 0) stopFind(); }, 1000);
    setTimeout(() => $("#findStop").focus(), 30);
  }
  function stopFind() {
    clearInterval(findTick);
    $("#findScreen").classList.remove("open");
    knob.style.transition = "none";
    knob.style.transform = "";
    toast("Stopped ringing · alarm volume restored");
  }
  $("#simulateFind").addEventListener("click", openFind);
  $("#findStop").addEventListener("click", stopFind);
  const knob = $("#knob");
  const track = $("#swipe");
  let kx = null;
  let kOff = 0;
  let kVel = 0;
  let kLast = { x: 0, t: 0 };
  knob.addEventListener("pointerdown", (e) => {
    knob.setPointerCapture(e.pointerId);
    kx = e.clientX; kVel = 0; kLast = { x: e.clientX, t: e.timeStamp };
    knob.style.transition = "none";
  });
  knob.addEventListener("pointermove", (e) => {
    if (kx == null) return;
    const max = track.clientWidth - knob.offsetWidth - 8;
    const raw = e.clientX - kx;
    // 1:1 inside the track, rubber-band past either end
    kOff = raw < 0 ? raw * 0.2 : raw > max ? max + (raw - max) * 0.2 : raw;
    const dt = e.timeStamp - kLast.t;
    if (dt > 0) kVel = (e.clientX - kLast.x) / dt;
    kLast = { x: e.clientX, t: e.timeStamp };
    knob.style.transform = `translateX(${kOff}px)`;
  });
  const knobEnd = () => {
    if (kx == null) return;
    const max = track.clientWidth - knob.offsetWidth - 8;
    const done = kOff > max * 0.6 || (kVel > 0.6 && kOff > max * 0.2);
    // finishes at the speed it was thrown; snap-back is quick
    const ms = reduce.matches ? 0 : done ? Math.max(120, Math.min(300, (max - kOff) / Math.max(kVel, 0.6))) : 180;
    knob.style.transition = `transform ${ms}ms cubic-bezier(0.23, 1, 0.32, 1)`;
    if (done) { knob.style.transform = `translateX(${max}px)`; setTimeout(stopFind, ms); }
    else knob.style.transform = "";
    kx = null; kOff = 0;
  };
  knob.addEventListener("pointerup", knobEnd);
  knob.addEventListener("pointercancel", knobEnd);
  knob.addEventListener("click", (e) => { if (e.detail === 0) stopFind(); }); // keyboard activation
  document.addEventListener("keydown", (e) => { if (e.key === "Escape" && $("#findScreen").classList.contains("open")) stopFind(); });

  /* shared with extras.js */
  window.T = { $, $$, icon, esc, toast, openSheet, closeSheet, go, apps, commands, renderApps, renderCommands, runCmd, devices, confirmAction, players, getActive: () => active, getSelectedDev: () => selectedDev, renderDevices };

  /* ---------- init ---------- */
  renderTransfers();
  renderFolders();
  renderClips();
  renderApps();
  renderPlayers();
  renderMedia();
  renderCommands();
  renderSinks();
  renderSelect();
  renderDevices();
  setActive("studio");
  function fromHash() {
    const h = location.hash.slice(1).split("/");
    if (!h[0] || !$("#s-" + h[0])) return;
    go(h[0], { sub: h[0] === "control" ? h[1] : undefined });
    if (h[0] === "mirror" && h[1]) $(`[data-mtab="${h[1]}"]`)?.click();
  }
  window.addEventListener("hashchange", fromHash);
  fromHash();
})();
