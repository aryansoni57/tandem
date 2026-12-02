/* Tandem mockup: features 1 to 12 from FEATURES_PLAN.md (F104 to F132). Uses helpers from app.js. */
(() => {
  "use strict";
  const { $, $$, icon, esc, toast, openSheet, closeSheet, apps, commands, renderApps, renderCommands, devices, confirmAction, renderDevices } = window.T;
  const reduce = matchMedia("(prefers-reduced-motion: reduce)");
  const checked = (el) => el.getAttribute("aria-checked") === "true";
  const setRadio = (group, v) => $$("[role=radio]", group).forEach((b) => b.setAttribute("aria-checked", String(b.dataset.v === v)));
  const radioVal = (group) => $("[role=radio][aria-checked=true]", group)?.dataset.v;
  function syncRoving(group) {
    $$("[role=radio]", group).forEach((b) => b.setAttribute("tabindex", b.getAttribute("aria-checked") === "true" ? "0" : "-1"));
  }
  $$("[role=radiogroup]").forEach(syncRoving);
  new MutationObserver((ms) => ms.forEach((m) => { const g = m.target.closest?.("[role=radiogroup]"); if (g) syncRoving(g); }))
    .observe(document.body, { subtree: true, attributes: true, attributeFilter: ["aria-checked"] });
  document.addEventListener("keydown", (e) => {
    const b = e.target.closest?.("[role=radiogroup] [role=radio]");
    if (!b) return;
    const keys = { ArrowRight: 1, ArrowDown: 1, ArrowLeft: -1, ArrowUp: -1 };
    if (!keys[e.key]) return;
    e.preventDefault();
    const all = $$("[role=radio]", b.closest("[role=radiogroup]"));
    const next = all[(all.indexOf(b) + keys[e.key] + all.length) % all.length];
    setRadio(b.closest("[role=radiogroup]"), next.dataset.v);
    next.focus();
  });
  document.addEventListener("click", (e) => {
    const b = e.target.closest("[role=radio]");
    if (b && b.closest("[role=radiogroup]")) setRadio(b.closest("[role=radiogroup]"), b.dataset.v);
    const c = e.target.closest("[data-chiptoggle]");
    if (c) c.setAttribute("aria-pressed", String(c.getAttribute("aria-pressed") !== "true"));
  });

  /* switches that dim the settings they own */
  const owned = { autosend: "#autosendBody", otp: "#otpBody", policy: "#policyBody", activity: "#actList", quiet: "#quietTimes" };
  document.addEventListener("click", (e) => {
    const sw = e.target.closest(".switch[data-toggle]");
    if (!sw || !owned[sw.dataset.toggle]) return;
    const on = checked(sw);
    $(owned[sw.dataset.toggle]).classList.toggle("is-off", !on);
    if (sw.dataset.toggle === "policy") renderPolicy();
    if (sw.dataset.toggle === "otp") toast(on ? "Codes go to the laptop clipboard" : "Codes stay on the phone");
  });

  /* ================= F115 F116 battery and data ================= */
  const phone = { battery: 64, saverOn: false, metered: false };
  function policyReason() {
    if (!checked($("[data-toggle=policy]"))) return null;
    const level = +$("#policyLevel").value;
    if (level > 0 && phone.battery < level) return "battery is low";
    if (phone.saverOn && checked($("[data-policy=saver]"))) return "Battery Saver is on";
    if (phone.metered && checked($("[data-policy=metered]"))) return "network is metered";
    return null;
  }
  function renderPolicy() {
    const r = policyReason();
    const v = +$("#policyLevel").value;
    $("#policyLevelVal").textContent = v === 0 ? "Never" : v + "%";
    ["#policyLine", "#policyLine2"].forEach((id) => {
      const el = $(id);
      el.classList.toggle("paused", !!r);
      el.innerHTML = r ? `${icon("pause", "ico ico-sm")}Paused: ${r}` : `${icon("check", "ico ico-sm")}Sync is running`;
    });
  }
  $("#policyLevel").addEventListener("input", renderPolicy);
  $$("[data-policy]").forEach((b) => b.addEventListener("click", () => setTimeout(renderPolicy)));
  $$("[data-phone]").forEach((b) => b.addEventListener("click", () => {
    $$("[data-phone]").forEach((x) => x.setAttribute("aria-pressed", String(x === b)));
    phone.battery = b.dataset.phone === "low" ? 12 : 64;
    phone.metered = b.dataset.phone === "metered";
    renderPolicy();
  }));

  /* ================= F123 laptop battery alert ================= */
  $("#alertLevel").addEventListener("input", (e) => ($("#alertVal").textContent = e.target.value + "%"));
  $("#alertSwitch").addEventListener("click", () => setTimeout(() => $("#alertLevel").disabled = !checked($("#alertSwitch"))));

  /* ================= F104 to F107 one-time codes ================= */
  const otpApps = [
    { name: "Google Messages", on: true }, { name: "Gmail", on: true }, { name: "HDFC Bank", on: false },
    { name: "Signal", on: false }, { name: "Outlook", on: false },
  ];
  function renderOtpApps() {
    $("#otpAppList").innerHTML = otpApps.map((a, i) => `
      <div class="row"><span class="glyph">${esc(a.name[0])}</span><div class="grow"><div class="t">${esc(a.name)}</div></div>
      <button class="switch" role="switch" aria-checked="${a.on}" aria-label="Scan ${esc(a.name)}" data-otpapp="${i}"></button></div>`).join("");
    const n = otpApps.filter((a) => a.on).length;
    $("#otpAppsNote").textContent = `${n} app${n === 1 ? "" : "s"} are scanned. Tap to choose.`;
  }
  document.addEventListener("click", (e) => {
    const s = e.target.closest("[data-otpapp]");
    if (s) setTimeout(() => { otpApps[+s.dataset.otpapp].on = checked(s); renderOtpApps(); });
  });
  $("#otpUndo").addEventListener("click", () => toast("Laptop clipboard cleared"));
  $("#otpDemo").addEventListener("click", () => {
    if (!checked($("[data-toggle=otp]"))) { toast("Turn on Send codes to laptop first"); return; }
    toast("Text from HDFC Bank: code found. Code sent to studio-thinkpad");
  });

  /* ================= F108 per-app rule ================= */
  let appEditing = null;
  document.addEventListener("click", (e) => {
    const b = e.target.closest("[data-appopen]");
    if (!b) return;
    appEditing = apps.find((a) => a.id === b.dataset.appopen);
    $("#appSheetTitle").textContent = appEditing.name;
    setRadio($("#appContent"), appEditing.content || (appEditing.on ? "Sync" : "Hidden"));
    setRadio($("#appWhen"), appEditing.when || "Default");
    openSheet("appSheet");
  });
  $("#appSave").addEventListener("click", () => {
    const content = radioVal($("#appContent"));
    const when = radioVal($("#appWhen"));
    Object.assign(appEditing, { content, when, on: content !== "Hidden" });
    appEditing.note = content === "Hidden" ? "Hidden" : `${content === "Sync" ? "Sync" : "App and title only"}${when === "Default" ? "" : " · " + when.toLowerCase()}`;
    renderApps();
    closeSheet($("#appSheet"));
  });
  apps[0].when = "Always"; apps[0].content = "Sync"; apps[0].note = "Sync · always";
  apps[4].when = "Only when locked"; apps[4].content = "Preview only"; apps[4].note = "App and title only · only when locked";
  renderApps();

  /* ================= F111 F112 command output + pins ================= */
  commands.splice(5, 0, { id: "k8", name: "Update packages", cmd: "sudo dnf -y upgrade", icon: "down", fail: 1,
    out: "Last metadata expiration check: 0:41:12 ago.\nDependencies resolved.\n" + Array.from({ length: 14 }, (_, i) => ` Upgrading  kf6-kio-6.${8 + (i % 3)}.0-1.fc41.x86_64  [${i + 1}/212]`).join("\n") + "\nError: Transaction test error: file /usr/lib64/libkio conflicts" });
  renderCommands();
  let lastCmd = null;
  const pinned = new Set(["k5"]);
  function renderPins() {
    const list = commands.filter((c) => pinned.has(c.id));
    $("#pinCards").innerHTML = list.map((c) => `
      <div class="pin">
        <div class="pin-head">${icon("pin", "ico ico-sm")}<span class="grow">${esc(c.name)}</span><span class="note">ran when this screen opened</span></div>
        <pre class="out" translate="no">${esc(c.out || "(no output sent)")}</pre>
      </div>`).join("");
    const btn = $("#pinBtn");
    if (btn && lastCmd) btn.textContent = pinned.has(lastCmd.id) ? `Unpin ${lastCmd.name}` : `Pin ${lastCmd.name} as a status card`;
  }
  $("#cmdOut").insertAdjacentHTML("afterend", '<button class="btn btn-sm hidden" id="pinBtn" style="margin-top:12px" data-feature="F112"></button>');
  $("#pinBtn").addEventListener("click", () => {
    if (!lastCmd) return;
    if (pinned.has(lastCmd.id)) pinned.delete(lastCmd.id); else pinned.add(lastCmd.id);
    renderPins();
    toast(pinned.has(lastCmd.id) ? `${lastCmd.name} pinned` : `${lastCmd.name} unpinned`);
  });
  function showRun(c) {
    lastCmd = c;
    const tag = $("#cmdState");
    tag.className = "tag";
    tag.textContent = "Running…";
    $("#cmdCut").classList.add("hidden");
    $("#cmdOut").textContent = `$ ${c.cmd}`;
    setTimeout(() => {
      const lines = (c.out || "(no output sent)").split("\n");
      const cut = lines.length > 12;
      $("#cmdOut").textContent = `$ ${c.cmd}\n` + (cut ? lines.slice(0, 12).join("\n") : lines.join("\n"));
      $("#cmdCut").classList.toggle("hidden", !cut);
      tag.className = c.fail ? "tag tag-danger" : "tag tag-ok";
      tag.textContent = c.fail ? `Failed (exit code ${c.fail})` : "Finished";
      $("#pinBtn").classList.remove("hidden");
      renderPins();
    }, reduce.matches ? 0 : 700);
  }
  document.addEventListener("click", (e) => {
    const b = e.target.closest("[data-cmd]");
    if (!b) return;
    const c = commands.find((x) => x.id === b.dataset.cmd);
    if (!c.danger) showRun(c);
  });
  $("#confirmRun").addEventListener("click", () => {
    const t = $("#confirmTitle").textContent;
    const c = commands.find((x) => t.includes(x.name) && x.danger);
    if (c) showRun(c);
  });
  renderPins();

  /* ================= F117 to F120 macro deck ================= */
  const keyStep = (mods, key) => ({ type: "keys", mods, key });
  const presets = [
    { name: "Copy", steps: [keyStep(["Ctrl"], "c")] },
    { name: "Paste", steps: [keyStep(["Ctrl"], "v")] },
    { name: "Undo", steps: [keyStep(["Ctrl"], "z")] },
    { name: "New tab", steps: [keyStep(["Ctrl"], "t")] },
    { name: "Close tab", steps: [keyStep(["Ctrl"], "w")] },
    { name: "Screenshot", steps: [keyStep([], "Print")] },
    { name: "Lock screen", steps: [keyStep(["Super"], "l")] },
    { name: "Play / pause", steps: [{ type: "media", action: "Play / pause" }] },
  ];
  let macros = [
    { id: "m1", name: "Copy", steps: [keyStep(["Ctrl"], "c")] },
    { id: "m2", name: "Paste", steps: [keyStep(["Ctrl"], "v")] },
    { id: "m3", name: "Lock screen", steps: [keyStep(["Super"], "l")] },
    { id: "m4", name: "Stand-up notes", steps: [keyStep(["Ctrl", "Alt"], "t"), { type: "delay", ms: 600 }, { type: "text", text: "code ~/notes/standup.md\n" }] },
    { id: "m5", name: "Back up and sleep", steps: [{ type: "command", cmd: "k3" }, { type: "delay", ms: 1000 }, { type: "command", cmd: "k2" }] },
    { id: "m6", name: "Present mode", steps: [{ type: "media", action: "Pause" }, keyStep([], "F5"), { type: "command", cmd: "k9" }] },
    { id: "m7", name: "End of day", steps: [{ type: "media", action: "Pause" }, { type: "command", cmd: "k7" }] },
  ];
  const cmdName = (id) => (commands.find((c) => c.id === id) || { name: "Do not disturb" }).name;
  function stepText(st) {
    if (st.type === "keys") return [...st.mods, st.key].join("+");
    if (st.type === "text") return `Type “${st.text.replace(/\n/g, "⏎").slice(0, 24)}”`;
    if (st.type === "command") return `Run ${cmdName(st.cmd)}`;
    if (st.type === "media") return st.action;
    return `Wait ${(st.ms / 1000).toFixed(1)} s`;
  }
  const isRisky = (m) => m.steps.some((st) => st.type === "command" && (commands.find((c) => c.id === st.cmd) || {}).danger);
  function renderDeck() {
    $("#deckGrid").innerHTML = macros.map((m, i) => `
      <div class="deck-tile">
        <button class="deck-run-btn needs-online" data-macro="${m.id}">
          <span class="deck-n">${i < 3 ? "Deck " + (i + 1) : ""}</span>
          <span class="deck-name">${esc(m.name)}</span>
          <span class="deck-steps" translate="no">${esc(m.steps.map(stepText).join(" · "))}</span>
        </button>
        <button class="iconbtn deck-edit" data-macro-edit="${m.id}" aria-label="Edit ${esc(m.name)}">${icon("edit", "ico ico-sm")}</button>
      </div>`).join("") || '<div class="empty"><strong>No macros yet</strong>Tap Add macro to make one, or start from a preset.</div>';
    const top = macros.slice(0, 3);
    [0, 1, 2].forEach((i) => { const n = $("#qsDeck" + i); if (n) n.textContent = top[i] ? top[i].name : "Not set"; });
    $("#widgetDeck").innerHTML = top.map((m) => `<button data-macro="${m.id}">${esc(m.name)}</button>`).join("");
    $("#shortcutList").innerHTML = macros.slice(0, 4).map((m) => `<button class="w-row w-short" data-macro="${m.id}">${icon("grid", "ico ico-sm")}${esc(m.name)}</button>`).join("");
    if (document.body.dataset.online === "false") $$(".deck-run-btn").forEach((b) => (b.disabled = true));
  }
  let runTimer = null;
  function runMacro(m) {
    clearTimeout(runTimer);
    const bar = $("#deckRun");
    bar.classList.remove("hidden", "failed");
    let i = 0;
    const failAt = m.steps.findIndex((st) => st.type === "command" && st.cmd === "k9");
    const tick = () => {
      if (failAt >= 0 && i === failAt) {
        bar.classList.add("failed");
        $("#deckRunMsg").textContent = `${m.name} stopped at step ${i + 1}: the laptop did not accept it`;
        return;
      }
      if (i >= m.steps.length) {
        $("#deckRunMsg").textContent = `${m.name} done`;
        runTimer = setTimeout(() => bar.classList.add("hidden"), 1400);
        return;
      }
      $("#deckRunMsg").textContent = `${m.name}… step ${i + 1} of ${m.steps.length}: ${stepText(m.steps[i])}`;
      i++;
      runTimer = setTimeout(tick, m.steps[i - 1].type === "delay" ? m.steps[i - 1].ms : 450);
    };
    tick();
  }
  $("#deckStop").addEventListener("click", () => {
    clearTimeout(runTimer);
    $("#deckRun").classList.add("hidden");
    toast("Macro stopped");
  });
  document.addEventListener("click", (e) => {
    const b = e.target.closest("[data-macro]");
    if (b) {
      if (b.disabled) return;
      const m = macros.find((x) => x.id === b.dataset.macro);
      if (!m) return;
      if (!b.closest("#c-deck")) { toast(`${m.name} sent to studio-thinkpad`); return; }
      if (isRisky(m)) confirmAction(`Run ${m.name}?`, "This macro runs a command that could shut down or log out your laptop.", "Run", () => runMacro(m));
      else runMacro(m);
    }
    const ed = e.target.closest("[data-macro-edit]");
    if (ed) openMacro(macros.find((x) => x.id === ed.dataset.macroEdit));
    const qs = e.target.closest("[data-deck-tile]");
    if (qs) { const m = macros[+qs.dataset.deckTile]; toast(m ? `${m.name} sent to studio-thinkpad` : "No macro on this tile yet"); }
  });
  // hold a tile to edit it
  let holdT = null;
  document.addEventListener("pointerdown", (e) => {
    const b = e.target.closest("#deckGrid [data-macro]");
    if (!b) return;
    holdT = setTimeout(() => { holdT = "fired"; openMacro(macros.find((x) => x.id === b.dataset.macro)); }, 550);
  });
  ["pointerup", "pointercancel", "pointerleave"].forEach((ev) => document.addEventListener(ev, () => { if (holdT && holdT !== "fired") clearTimeout(holdT); }));
  document.addEventListener("click", (e) => { if (holdT === "fired" && e.target.closest("#deckGrid")) { e.stopImmediatePropagation(); holdT = null; } }, true);

  /* editor */
  let editing = null;
  let draft = [];
  const mediaActions = ["Play / pause", "Pause", "Next", "Previous"];
  const safeCmds = () => commands;
  function renderSteps() {
    $("#macroSteps").innerHTML = draft.map((st, i) => {
      let field = "";
      if (st.type === "keys") field = `<input name="step-${i}" autocomplete="off" aria-label="Keys for step ${i + 1}" value="${esc([...st.mods, st.key].join("+"))}" data-stepf="${i}" spellcheck="false" autocomplete="off">`;
      if (st.type === "text") field = `<input name="step-${i}" aria-label="Text for step ${i + 1}" value="${esc(st.text)}" data-stepf="${i}" autocomplete="off">`;
      if (st.type === "delay") field = `<input name="step-${i}" autocomplete="off" aria-label="Delay in milliseconds for step ${i + 1}" type="number" min="100" step="100" value="${st.ms}" data-stepf="${i}"> <span class="note">ms</span>`;
      if (st.type === "media") field = `<select name="step-${i}" class="select" aria-label="Media action for step ${i + 1}" data-stepf="${i}">${mediaActions.map((a) => `<option ${a === st.action ? "selected" : ""}>${a}</option>`).join("")}</select>`;
      if (st.type === "command") field = `<select name="step-${i}" class="select" aria-label="Command for step ${i + 1}" data-stepf="${i}">${safeCmds().map((c) => `<option value="${c.id}" ${c.id === st.cmd ? "selected" : ""}>${esc(c.name)}${c.danger ? " (asks first)" : ""}</option>`).join("")}</select>`;
      const label = { keys: "Key", text: "Text", command: "Command", media: "Media", delay: "Delay" }[st.type];
      return `<li class="step-row"><span class="step-k">${i + 1}. ${label}</span><span class="step-f">${field}</span>
        <span class="step-btns"><button class="iconbtn" data-stepmove="${i}" data-dir="-1" aria-label="Move step up" ${i === 0 ? "disabled" : ""}>${icon("up2", "ico ico-sm")}</button>
        <button class="iconbtn" data-stepmove="${i}" data-dir="1" aria-label="Move step down" ${i === draft.length - 1 ? "disabled" : ""}>${icon("chev", "ico ico-sm")}</button>
        <button class="iconbtn" data-stepdel="${i}" aria-label="Remove step">${icon("x", "ico ico-sm")}</button></span></li>`;
    }).join("") || '<li class="note">Add at least one step.</li>';
    $("#macroTextWarn").classList.toggle("hidden", !draft.some((st) => st.type === "text"));
  }
  function openMacro(m) {
    editing = m || null;
    draft = m ? JSON.parse(JSON.stringify(m.steps)) : [];
    $("#macroTitle").textContent = m ? "Edit macro" : "New macro";
    $("#macroName").value = m ? m.name : "";
    $("#macroDelete").classList.toggle("hidden", !m);
    $("#macroErr").textContent = "";
    renderSteps();
    openSheet("macroSheet");
  }
  $("#deckAdd").addEventListener("click", () => openMacro(null));
  $("#macroPresets").innerHTML = presets.map((p, i) => `<button class="chip" data-preset="${i}">${esc(p.name)}</button>`).join("");
  $("#macroPresets").addEventListener("click", (e) => {
    const b = e.target.closest("[data-preset]");
    if (!b) return;
    const p = presets[+b.dataset.preset];
    $("#macroName").value = p.name;
    draft = JSON.parse(JSON.stringify(p.steps));
    renderSteps();
  });
  $("#macroAddStep").addEventListener("click", (e) => {
    const b = e.target.closest("[data-step-add]");
    if (!b) return;
    const t = b.dataset.stepAdd;
    draft.push(t === "keys" ? keyStep(["Ctrl"], "s") : t === "text" ? { type: "text", text: "" } : t === "command" ? { type: "command", cmd: "k1" } : t === "media" ? { type: "media", action: "Play / pause" } : { type: "delay", ms: 500 });
    renderSteps();
  });
  $("#macroSteps").addEventListener("input", (e) => {
    const f = e.target.closest("[data-stepf]");
    if (!f) return;
    const st = draft[+f.dataset.stepf];
    if (st.type === "keys") { const parts = f.value.split("+").map((x) => x.trim()).filter(Boolean); st.key = parts.pop() || ""; st.mods = parts; }
    if (st.type === "text") st.text = f.value;
    if (st.type === "delay") st.ms = Math.max(100, +f.value || 100);
  });
  $("#macroSteps").addEventListener("change", (e) => {
    const f = e.target.closest("select[data-stepf]");
    if (!f) return;
    const st = draft[+f.dataset.stepf];
    if (st.type === "media") st.action = f.value; else st.cmd = f.value;
  });
  $("#macroSteps").addEventListener("click", (e) => {
    const mv = e.target.closest("[data-stepmove]");
    if (mv) { const i = +mv.dataset.stepmove; const j = i + +mv.dataset.dir; [draft[i], draft[j]] = [draft[j], draft[i]]; renderSteps(); }
    const del = e.target.closest("[data-stepdel]");
    if (del) { draft.splice(+del.dataset.stepdel, 1); renderSteps(); }
  });
  $("#macroSave").addEventListener("click", () => {
    const name = $("#macroName").value.trim();
    if (!name) { $("#macroErr").textContent = "Give the macro a name."; $("#macroName").focus(); return; }
    if (!draft.length) { $("#macroErr").textContent = "Add at least one step."; return; }
    if (editing) Object.assign(editing, { name, steps: draft });
    else macros.push({ id: "m" + Date.now(), name, steps: draft });
    renderDeck();
    closeSheet($("#macroSheet"));
    toast(`${name} saved`);
  });
  $("#macroDelete").addEventListener("click", () => {
    if (!editing) return;
    const m = editing;
    closeSheet($("#macroSheet"));
    confirmAction(`Delete ${m.name}?`, "The macro and its tile, widget button and shortcut go away.", "Delete", () => {
      macros = macros.filter((x) => x !== m);
      renderDeck();
      toast(`${m.name} deleted`);
    });
  });
  commands.push({ id: "k9", name: "Do not disturb", cmd: "kde-dnd --on", icon: "moon", hidden: true });
  renderCommands();
  renderDeck();

  /* ================= F121 dictation ================= */
  let dictating = false;
  let dictT = null;
  const heard = "Running ten minutes late, start the stand-up without me.";
  $("#dictateBtn").addEventListener("click", (e) => {
    const b = e.currentTarget;
    dictating = !dictating;
    b.setAttribute("aria-pressed", String(dictating));
    b.querySelector("span").textContent = dictating ? "Stop dictating" : "Dictate";
    $("#dictateStatus").classList.toggle("hidden", !dictating);
    $("#dictateStatus").classList.remove("err");
    clearTimeout(dictT);
    if (dictating) {
      $("#dictateMsg").textContent = "Listening. Speech stays on this phone.";
      dictT = setTimeout(() => {
        $("#keyLog").textContent = `Typed on laptop: “${heard}”`;
        dictating = false;
        b.setAttribute("aria-pressed", "false");
        b.querySelector("span").textContent = "Dictate";
        $("#dictateStatus").classList.add("hidden");
      }, 2600);
    }
  });
  $("#keyboardHelp")?.remove();
  $("#dictateStatus").insertAdjacentHTML("afterend", `<details class="help" id="keyboardHelp"><summary>If dictation does not work</summary>
    <ul class="note"><li>This phone has no speech recognition service.</li><li>Did not hear anything. Try again.</li><li>Speech recognition needs a network connection here.</li><li>Dictation did not work. Check the microphone permission.</li>
    <li>When the phone's own service is used: your phone's speech service may send audio to its provider.</li></ul></details>`);

  /* ================= F124 to F126 rules ================= */
  const triggers = {
    connected: "Laptop connects", disconnected: "Laptop disconnects", wifiEnter: "Join Wi‑Fi", wifiLeave: "Leave Wi‑Fi", charging: "Charging",
    battery: "Battery low", locked: "Screen off", lockedFor: "Screen off for a while", call: "Call comes in", time: "Time of day",
  };
  const actionOpts = () => [["lock", "Lock laptop"], ["pause", "Pause media"], ["ping", "Ping"], ["vol0", "Volume 0%"], ["vol30", "Volume 30%"],
    ...macros.filter((m) => !isRisky(m)).map((m) => ["macro:" + m.id, "Run macro " + m.name]),
    ...commands.filter((c) => !c.danger && !c.hidden).map((c) => ["cmd:" + c.id, "Run " + c.name])];
  const actLabel = (a) => (actionOpts().find((o) => o[0] === a) || [a, a])[1];
  let rules = [
    { id: "r1", on: true, name: "Pause laptop music on call", when: "call", conn: true, actions: ["pause"] },
    { id: "r2", on: true, name: "Lock laptop when I leave", when: "wifiLeave", ssid: "Home-5G", conn: true, actions: ["lock"] },
    { id: "r3", on: false, name: "Mute laptop at night", when: "time", time: "22:00", conn: true, actions: ["vol0"] },
  ];
  const templates = [
    { name: "Pause laptop music on call", when: "call", actions: ["pause"] },
    { name: "Lock laptop when I leave", when: "wifiLeave", ssid: "", actions: ["lock"] },
    { name: "Lock laptop when phone is locked for 5 min", when: "lockedFor", actions: ["lock"] },
    { name: "Mute laptop at night", when: "time", time: "22:00", actions: ["vol0"] },
  ];
  function whenText(r, lower) {
    const label = lower ? triggers[r.when].toLowerCase().replace("wi‑fi", "Wi‑Fi") : triggers[r.when];
    if (r.when === "wifiEnter" || r.when === "wifiLeave") return `${label} ${r.ssid || "…"}`;
    if (r.when === "time") return `${lower ? "at" : "At"} ${r.time}`;
    return label;
  }
  function renderRules() {
    $("#ruleList").innerHTML = rules.map((r) => `
      <li class="item">
        <span class="glyph">${icon("rules")}</span>
        <button class="grow appopen" data-rule="${r.id}"><span class="t" style="display:block">${esc(r.name)}</span><span class="d" style="display:block">When ${esc(whenText(r, true))}, ${esc(r.actions.map((x) => { const l = actLabel(x); return x.startsWith("macro:") || x.startsWith("cmd:") ? l : l.toLowerCase(); }).join(", "))}</span></button>
        <button class="switch" role="switch" aria-checked="${r.on}" aria-label="${esc(r.name)}" data-rule-on="${r.id}"></button>
      </li>`).join("") || '<li class="empty"><strong>No rules yet</strong>Tap Add rule and start from a template.</li>';
    $("#rulesMini").innerHTML = rules.slice(0, 3).map((r) => `
      <li class="item"><span class="glyph">${icon("rules")}</span><div class="grow"><div class="t">${esc(r.name)}</div><div class="d">${esc(whenText(r))}</div></div>
      <span class="tag ${r.on ? "tag-ok" : ""}">${r.on ? "On" : "Off"}</span></li>`).join("");
  }
  $("#ruleTemplates").innerHTML = templates.map((t, i) => `<button class="chip" data-tpl="${i}">${esc(t.name)}</button>`).join("");
  $("#ruleWhen").innerHTML = Object.entries(triggers).map(([k, v]) => `<option value="${k}">${v}</option>`).join("");
  let rEditing = null;
  let rDraft = null;
  function syncRuleFields() {
    const w = $("#ruleWhen").value;
    $("#ruleSsidRow").classList.toggle("hidden", !(w === "wifiEnter" || w === "wifiLeave"));
    $("#ruleTimeRow").classList.toggle("hidden", w !== "time");
    const note = $("#ruleNote");
    note.classList.toggle("hidden", !(w === "disconnected" || w === "wifiEnter" || w === "wifiLeave"));
    note.textContent = w === "disconnected"
      ? "The link is already gone when this happens, so actions on the laptop cannot run. Use it to change phone settings only."
      : "Android shows a Wi-Fi name only to apps that may see your location. You will be asked to allow it when you save.";
  }
  function renderRuleActions() {
    $("#ruleActions").innerHTML = rDraft.actions.map((a, i) => `<li class="step-row"><span class="step-k">${i + 1}.</span><span class="step-f">${esc(actLabel(a))}</span>
      <span class="step-btns"><button class="iconbtn" data-ract-del="${i}" aria-label="Remove ${esc(actLabel(a))}">${icon("x", "ico ico-sm")}</button></span></li>`).join("") || '<li class="note">Add an action.</li>';
    $("#ruleActionAdd").innerHTML = '<option value="">Add an action…</option>' + actionOpts().map(([k, v]) => `<option value="${k}">${esc(v)}</option>`).join("");
  }
  function openRule(r, tpl) {
    rEditing = r || null;
    rDraft = JSON.parse(JSON.stringify(r || { name: tpl?.name || "", when: tpl?.when || "connected", ssid: tpl?.ssid || "", time: tpl?.time || "22:00", conn: true, window: false, actions: tpl?.actions || [] }));
    $("#ruleTitle").textContent = r ? "Edit rule" : "New rule";
    $("#ruleName").value = rDraft.name;
    $("#ruleWhen").value = rDraft.when;
    $("#ruleSsid").value = rDraft.ssid || "";
    $("#ruleTime").value = rDraft.time || "22:00";
    $("#ruleCondConn").setAttribute("aria-checked", String(rDraft.conn !== false));
    $("#ruleCondTime").setAttribute("aria-checked", String(!!rDraft.window));
    $("#ruleDelete").classList.toggle("hidden", !r);
    $("#ruleErr").textContent = "";
    syncRuleFields();
    renderRuleActions();
    openSheet("ruleSheet");
  }
  $("#ruleAdd").addEventListener("click", () => openRule(null));
  $("#ruleTemplates").addEventListener("click", (e) => { const b = e.target.closest("[data-tpl]"); if (b) openRule(null, templates[+b.dataset.tpl]); });
  $("#ruleWhen").addEventListener("change", syncRuleFields);
  $("#ruleActionAdd").addEventListener("change", (e) => { if (e.target.value) { rDraft.actions.push(e.target.value); renderRuleActions(); } });
  $("#ruleActions").addEventListener("click", (e) => { const b = e.target.closest("[data-ract-del]"); if (b) { rDraft.actions.splice(+b.dataset.ractDel, 1); renderRuleActions(); } });
  $("#ruleSave").addEventListener("click", () => {
    const err = $("#ruleErr");
    const name = $("#ruleName").value.trim();
    const when = $("#ruleWhen").value;
    const ssid = $("#ruleSsid").value.trim();
    if (!name) { err.textContent = "Give the rule a name."; $("#ruleName").focus(); return; }
    if ((when === "wifiEnter" || when === "wifiLeave") && !ssid) { err.textContent = "Type the Wi-Fi name, such as Home-5G."; $("#ruleSsid").focus(); return; }
    if (!rDraft.actions.length) { err.textContent = "Add at least one action."; return; }
    if (when === "disconnected") { err.textContent = "Laptop disconnects cannot run actions on the laptop. Pick another trigger."; return; }
    Object.assign(rDraft, { name, when, ssid, time: $("#ruleTime").value, conn: checked($("#ruleCondConn")), window: checked($("#ruleCondTime")), on: rEditing ? rEditing.on : true });
    if (rEditing) Object.assign(rEditing, rDraft); else rules.push({ ...rDraft, id: "r" + Date.now() });
    renderRules();
    closeSheet($("#ruleSheet"));
    toast(`${name} saved`);
  });
  $("#ruleDelete").addEventListener("click", () => {
    const r = rEditing;
    closeSheet($("#ruleSheet"));
    confirmAction(`Remove ${r.name}?`, "The rule stops running. Templates stay available.", "Remove", () => { rules = rules.filter((x) => x !== r); renderRules(); toast("Rule removed"); });
  });
  document.addEventListener("click", (e) => {
    const b = e.target.closest("[data-rule]");
    if (b) openRule(rules.find((r) => r.id === b.dataset.rule));
    const s = e.target.closest("[data-rule-on]");
    if (s) setTimeout(() => { rules.find((r) => r.id === s.dataset.ruleOn).on = checked(s); renderRules(); });
  });

  /* ================= F129 F130 guest access ================= */
  const scopes = ["Ping", "Battery", "Clipboard", "Share", "Notifications", "Calls and texts", "Remote input", "Media", "Run commands", "Find my phone", "Phone storage"];
  let gDev = null;
  document.addEventListener("click", (e) => {
    const b = e.target.closest("[data-guest]");
    if (!b) return;
    gDev = devices.find((d) => d.id === b.dataset.guest);
    $("#guestFor").textContent = "For " + gDev.name;
    setRadio($("#guestEnds"), gDev.guest ? gDev.guest.key : "none");
    const chosen = gDev.guest && gDev.guest.scopes ? gDev.guest.scopes.split(/, | and /) : scopes;
    $("#guestScopes").innerHTML = scopes.map((sc, i) => `<label class="check"><input type="checkbox" id="gs${i}" name="scopes" value="${sc}" ${chosen.includes(sc) ? "checked" : ""}> ${sc}</label>`).join("");
    openSheet("guestSheet");
  });
  $("#guestApply").addEventListener("click", () => {
    const ends = radioVal($("#guestEnds"));
    const picked = $$("#guestScopes input:checked").map((i) => i.value);
    const limited = picked.length < scopes.length;
    const join = (a) => (a.length > 1 ? a.slice(0, -1).join(", ") + " and " + a[a.length - 1] : a[0] || "nothing");
    const endsAt = { "1 hour": "today at 15:40", "1 day": "tomorrow at 14:40", "1 week": "on 1 December" }[ends];
    gDev.guest = ends === "none" && !limited ? null : { key: ends, ends: endsAt || "never", scopes: limited ? join(picked) : "" };
    if (gDev.guest && ends === "none") gDev.guest.ends = "never";
    closeSheet($("#guestSheet"));
    renderDevices();
    toast(gDev.guest ? `${gDev.name} is now a guest` : `${gDev.name} has full access`);
  });

  /* ================= F131 F132 remote reach ================= */
  const addrs = { studio: ["100.101.7.22"], office: [] };
  let vpnOn = false;
  const devKey = () => (addrs[window.T.getSelectedDev()] ? window.T.getSelectedDev() : "studio");
  function renderReach() {
    const list = addrs[devKey()] || [];
    $("#addrList").innerHTML = list.map((a, i) => `<li class="item" style="min-height:52px">${icon("globe")}<span class="grow mono" translate="no">${esc(a)}</span><button class="iconbtn" data-addr-del="${i}" aria-label="Remove ${esc(a)}">${icon("x", "ico ico-sm")}</button></li>`).join("")
      || '<li class="note" style="padding:12px 0">No address to try yet. Add one below.</li>';
    $("#vpnState").classList.toggle("on", vpnOn);
    $("#vpnMsg").textContent = vpnOn ? "A VPN is on. Tandem keeps trying the addresses below while a laptop is out of reach." : "No VPN is on. Tandem tries these addresses only when you tap Reconnect.";
    $("#vpnToggle").textContent = vpnOn ? "Preview: VPN off" : "Preview: VPN on";
  }
  $("#addrForm").addEventListener("submit", (e) => {
    e.preventDefault();
    const v = $("#addrInput").value.trim();
    const ok = /^(\d{1,3})(\.\d{1,3}){3}$/.test(v) && v.split(".").every((n) => +n <= 255);
    if (!ok) { $("#addrErr").textContent = "Type the address as numbers, such as 100.64.1.2."; $("#addrInput").focus(); return; }
    $("#addrErr").textContent = "";
    (addrs[devKey()] = addrs[devKey()] || []).push(v);
    $("#addrInput").value = "";
    renderReach();
  });
  $("#addrList").addEventListener("click", (e) => {
    const b = e.target.closest("[data-addr-del]");
    if (!b) return;
    const i = +b.dataset.addrDel;
    const addr = addrs[devKey()][i];
    confirmAction(`Remove ${addr}?`, "Tandem stops trying this address. You can add it again later.", "Remove", () => { addrs[devKey()].splice(i, 1); renderReach(); toast("Address removed"); });
  });
  $("#reconnect").addEventListener("click", () => {
    const n = (addrs[devKey()] || []).length;
    toast(n ? `Asked ${n} address${n === 1 ? "" : "es"} to connect` : "No address to try yet. Add one above.");
  });
  $("#vpnToggle").addEventListener("click", () => { vpnOn = !vpnOn; renderReach(); });

  /* ================= F113 F114 activity log ================= */
  const activity = {
    studio: [
      ["Clipboard", "clipboard", "in", "10:02"], ["Share", "share.request", "in", "09:12"], ["Notifications", "notification.reply", "in", "09:08"],
      ["Run commands", "runcommand.request", "out", "08:51"], ["Battery", "battery", "in", "08:50"], ["Share", "share.request", "out", "08:40"],
      ["Clipboard", "clipboard", "out", "08:31"], ["Notifications", "notification.action", "in", "08:02"],
    ],
    office: [["Share", "share.request", "in", "Yesterday"], ["Clipboard", "clipboard", "in", "Yesterday"]],
  };
  let actFilter = "All";
  function renderActivity() {
    const key = activity[window.T.getSelectedDev()] ? window.T.getSelectedDev() : "studio";
    const rows = activity[key] || [];
    const kinds = ["All", ...new Set(rows.map((r) => r[0]))];
    if (!kinds.includes(actFilter)) actFilter = "All";
    $("#actFilters").innerHTML = kinds.map((k) => `<button class="chip" aria-pressed="${k === actFilter}" data-actf="${esc(k)}">${esc(k)}</button>`).join("");
    const shown = rows.filter((r) => actFilter === "All" || r[0] === actFilter);
    $("#actList").innerHTML = shown.map((r) => `<li class="item" style="min-height:52px"><span class="glyph">${icon(r[2] === "in" ? "down" : "up")}</span>
      <div class="grow"><div class="t">${esc(r[0])}</div><div class="d mono" translate="no" style="font-size:12px">kdeconnect.${esc(r[1])} · ${r[2] === "in" ? "from laptop" : "to laptop"}</div></div><span class="note">${r[3]}</span></li>`).join("")
      || '<li class="empty"><strong>Nothing yet</strong>Entries show up as the laptop uses this phone.</li>';
  }
  $("#actFilters").addEventListener("click", (e) => { const b = e.target.closest("[data-actf]"); if (b) { actFilter = b.dataset.actf; renderActivity(); } });
  $("#actClear").addEventListener("click", () => {
    const key = window.T.getSelectedDev();
    const d = devices.find((x) => x.id === key);
    confirmAction(`Clear the log for ${d ? d.name : "this laptop"}?`, "This removes the entries on this phone. It cannot be undone.", "Clear log", () => { activity[key] = []; renderActivity(); toast("Log cleared"); });
  });
  document.addEventListener("click", (e) => { if (e.target.closest("[data-dev]")) setTimeout(() => { renderActivity(); renderReach(); }); });

  /* ================= init ================= */
  renderPolicy();
  renderOtpApps();
  renderRules();
  renderReach();
  renderActivity();
  $("#deviceSelect").addEventListener("change", () => setTimeout(renderDeck));
  $("#offlineBtn").addEventListener("click", () => setTimeout(renderDeck));
})();
