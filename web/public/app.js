"use strict";

(() => {
  // Session token is held strictly in memory (never written to localStorage or sessionStorage)
  const state = {
    token: null,
    user: null,
    devices: [],
    history: [],
    alerts: [],
    selectedDeviceId: null,
    activeRoute: "dashboard",
    authMode: "login",
    activePairing: null,
    deferredInstallPrompt: null,
    pinModalCallback: null,
  };

  const ROUTE_TITLES = {
    dashboard: "Dashboard",
    locate: "Locate & Maps",
    devices: "Devices & Pairing",
    history: "Location History",
    alerts: "Security Alerts",
    profile: "Profile & Security",
  };

  function $(id) {
    return document.getElementById(id);
  }

  function el(tag, attrs = {}, children = []) {
    const node = document.createElement(tag);
    for (const [k, v] of Object.entries(attrs)) {
      if (v === undefined || v === null) continue;
      if (k === "className") {
        node.className = v;
      } else if (k === "text") {
        node.textContent = String(v);
      } else if (k.startsWith("on") && typeof v === "function") {
        node.addEventListener(k.slice(2).toLowerCase(), v);
      } else if (k === "dataset" && typeof v === "object") {
        Object.assign(node.dataset, v);
      } else {
        node.setAttribute(k, String(v));
      }
    }
    for (const child of children) {
      if (child === null || child === undefined) continue;
      node.appendChild(typeof child === "string" ? document.createTextNode(child) : child);
    }
    return node;
  }

  function clearNode(node) {
    while (node.firstChild) node.removeChild(node.firstChild);
  }

  let toastTimer = null;
  function showToast(message) {
    const toast = $("toast");
    toast.textContent = message;
    toast.classList.remove("hidden");
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => toast.classList.add("hidden"), 3800);
  }

  function setError(id, msg) {
    const box = $(id);
    if (!box) return;
    if (!msg) {
      box.textContent = "";
      box.classList.add("hidden");
    } else {
      box.textContent = msg;
      box.classList.remove("hidden");
    }
  }

  function formatCoords(lat, lng) {
    return `${Number(lat).toFixed(6)}, ${Number(lng).toFixed(6)}`;
  }

  function formatTime(ms) {
    if (!ms) return "Never";
    const d = new Date(ms);
    return d.toLocaleString(undefined, {
      year: "numeric",
      month: "short",
      day: "numeric",
      hour: "2-digit",
      minute: "2-digit",
      second: "2-digit",
    });
  }

  function formatRelative(ms) {
    if (!ms) return "No check-in yet";
    const diffSec = Math.max(0, Math.floor((Date.now() - ms) / 1000));
    if (diffSec < 60) return `${diffSec}s ago`;
    if (diffSec < 3600) return `${Math.floor(diffSec / 60)}m ago`;
    if (diffSec < 86400) return `${Math.floor(diffSec / 3600)}h ago`;
    return `${Math.floor(diffSec / 86400)}d ago`;
  }

  function statusPillInfo(status) {
    switch (status) {
      case "ONLINE":
        return { label: "ONLINE (VERIFIED)", cls: "pill pill--emerald" };
      case "STOLEN":
        return { label: "STOLEN", cls: "pill pill--coral" };
      case "CONSENT_REVOKED":
        return { label: "CONSENT REVOKED", cls: "pill pill--coral" };
      case "OFFLINE":
        return { label: "OFFLINE", cls: "pill pill--amber" };
      default:
        return { label: "AWAITING GPS", cls: "pill pill--amber" };
    }
  }

  function detectBrowserInfo() {
    const ua = navigator.userAgent || "";
    let os = "Unknown OS";
    if (/Android/i.test(ua)) os = "Android";
    else if (/iPhone|iPad|iPod/i.test(ua)) os = "iOS";
    else if (/Windows/i.test(ua)) os = "Windows";
    else if (/Mac OS X/i.test(ua)) os = "macOS";
    else if (/Linux/i.test(ua)) os = "Linux";

    let browser = "Web Browser";
    if (/Edg\//i.test(ua)) browser = "Microsoft Edge";
    else if (/Chrome\//i.test(ua) && !/Edg\//i.test(ua)) browser = "Google Chrome";
    else if (/Safari\//i.test(ua) && !/Chrome\//i.test(ua)) browser = "Safari";
    else if (/Firefox\//i.test(ua)) browser = "Firefox";

    return {
      manufacturer: os === "iOS" || os === "macOS" ? "Apple" : os === "Android" ? "Android Device" : os,
      model: `${browser} on ${os}`,
      platform: "Web PWA",
      osVersion: os,
    };
  }

  async function readBrowserBattery() {
    if (typeof navigator.getBattery !== "function") return null;
    try {
      const bat = await navigator.getBattery();
      return {
        batteryPercent: Math.round((bat.level || 0) * 100),
        isCharging: Boolean(bat.charging),
      };
    } catch {
      return null;
    }
  }

  function readNetworkType() {
    if (!navigator.onLine) return "Offline";
    const conn = navigator.connection || navigator.mozConnection || navigator.webkitConnection;
    if (conn && conn.effectiveType) return `Online (${String(conn.effectiveType).toUpperCase()})`;
    return "Online";
  }

  async function api(pathname, options = {}) {
    const headers = { ...(options.headers || {}) };
    if (options.body !== undefined) {
      headers["Content-Type"] = "application/json";
    }
    if (state.token) {
      headers.Authorization = `Bearer ${state.token}`;
    }
    const res = await fetch(pathname, {
      method: options.method || "GET",
      headers,
      body: options.body !== undefined ? JSON.stringify(options.body) : undefined,
    });
    const data = await res.json().catch(() => ({}));
    if (!res.ok) {
      if (res.status === 401 && state.token) {
        clearSession();
        showView("auth");
      }
      throw new Error(data.error || `Request failed (${res.status}).`);
    }
    return data;
  }

  function clearSession() {
    state.token = null;
    state.user = null;
    state.devices = [];
    state.history = [];
    state.alerts = [];
    state.selectedDeviceId = null;
    state.activePairing = null;
  }

  function showView(name) {
    $("landing-view").classList.toggle("hidden", name !== "landing");
    $("auth-view").classList.toggle("hidden", name !== "auth");
    $("app-view").classList.toggle("hidden", name !== "app");
  }

  function setAuthMode(mode) {
    state.authMode = mode;
    const isReg = mode === "register";
    $("tab-login").classList.toggle("active", !isReg);
    $("tab-login").setAttribute("aria-selected", String(!isReg));
    $("tab-register").classList.toggle("active", isReg);
    $("tab-register").setAttribute("aria-selected", String(isReg));
    $("register-fields").classList.toggle("hidden", !isReg);
    $("register-pin-wrap").classList.toggle("hidden", !isReg);
    $("auth-submit-btn").textContent = isReg ? "Create Protected Account" : "Sign In";
    $("auth-password").setAttribute("autocomplete", isReg ? "new-password" : "current-password");
    setError("auth-error", "");
  }

  function openAuth(mode = "login") {
    setAuthMode(mode);
    showView("auth");
  }

  function setRoute(route) {
    if (!ROUTE_TITLES[route]) return;
    state.activeRoute = route;
    $("topbar-title").textContent = ROUTE_TITLES[route];

    document.querySelectorAll(".page").forEach((section) => {
      section.classList.toggle("hidden", section.id !== `route-${route}`);
    });
    document.querySelectorAll("[data-route]").forEach((btn) => {
      btn.classList.toggle("active", btn.dataset.route === route);
    });
    renderAll();
  }

  function getSelectedDevice() {
    if (!state.devices.length) return null;
    return state.devices.find((d) => d.id === state.selectedDeviceId) || state.devices[0];
  }

  function computeSecurityScore() {
    if (!state.devices.length) return 35;
    let score = 40;
    if (state.user && state.user.hasCustomPin) score += 20;
    if (state.devices.some((d) => d.hasRealGpsFix)) score += 20;
    if (state.user && state.user.emergencyContactPhone) score += 10;
    if (state.devices.every((d) => d.consentVerified)) score += 10;
    if (state.devices.some((d) => d.status === "STOLEN")) score = Math.min(score, 55);
    return Math.min(100, score);
  }

  async function refreshAllData() {
    if (!state.token) return;
    const [meRes, devRes, histRes, alertRes, pairRes] = await Promise.all([
      api("/api/auth/me"),
      api("/api/devices"),
      api("/api/location-history"),
      api("/api/alerts"),
      api("/api/devices/pairing-code"),
    ]);
    state.user = meRes.user;
    state.devices = devRes.devices || [];
    state.history = histRes.history || [];
    state.alerts = alertRes.alerts || [];
    state.activePairing = pairRes.active || null;

    if (!state.selectedDeviceId && state.devices.length) {
      state.selectedDeviceId = state.devices[0].id;
    } else if (state.selectedDeviceId && !state.devices.some((d) => d.id === state.selectedDeviceId)) {
      state.selectedDeviceId = state.devices[0]?.id || null;
    }
    renderAll();
  }

  function renderDeviceCard(device, showManageButtons = false) {
    const pill = statusPillInfo(device.status);
    const coordsText = device.hasRealGpsFix
      ? `${formatCoords(device.latitude, device.longitude)} (±${Math.round(device.accuracyMeters || 0)}m)`
      : "No verified GPS fix captured yet";

    const isShared = device.role === "SHARED_REPORTER";
    const card = el("article", { className: "card device-card" }, [
      el("div", { className: "row-between" }, [
        el("div", {}, [
          el("h4", { text: device.name }),
          el("div", { className: "device-card__meta", text: `${device.model} · ID: ${device.id} · ${isShared ? "Shared With Controller" : "Owned"}` }),
        ]),
        el("span", { className: pill.cls, text: pill.label }),
      ]),
      el("div", { className: "device-card__coords", text: coordsText }),
      el("div", {
        className: "device-card__meta",
        text: `Updated: ${device.gpsCapturedAt || device.lastSeenAt ? `${formatRelative(device.gpsCapturedAt || device.lastSeenAt)} · ${formatTime(device.gpsCapturedAt || device.lastSeenAt)}` : "Never"} · Battery: ${device.batteryPercent !== null ? `${device.batteryPercent}%${device.isCharging ? " (Charging)" : ""}` : "Unavailable"}`,
      }),
    ]);

    const actions = el("div", { className: "action-row" });
    actions.appendChild(
      el("button", {
        className: "btn btn--primary btn--sm",
        type: "button",
        text: isShared ? "Send This Browser's GPS" : "Locate & Map",
        onClick: () => {
          state.selectedDeviceId = device.id;
          setRoute("locate");
        },
      })
    );

    if (showManageButtons) {
      if (!isShared || device.consentVerified) {
        actions.appendChild(
          el("button", {
            className: "btn btn--outline btn--sm",
            type: "button",
            text: device.consentVerified ? "Revoke Consent" : "Restore Consent",
            onClick: async () => {
              try {
                await api(`/api/devices/${encodeURIComponent(device.id)}`, {
                  method: "PATCH",
                  body: { consentVerified: !device.consentVerified },
                });
                showToast(device.consentVerified ? "Location consent revoked." : "Location consent enabled.");
                await refreshAllData();
              } catch (err) {
                showToast(err.message);
              }
            },
          })
        );
      }
      if (!isShared) {
        actions.appendChild(
          el("button", {
            className: "btn btn--danger-outline btn--sm",
            type: "button",
            text: "Remove (PIN)",
            onClick: () => {
              requestOwnerPin(`Remove ${device.name}`, "Enter your private 4-digit Owner PIN to remove this device.", async (pin) => {
                await api(`/api/devices/${encodeURIComponent(device.id)}`, {
                  method: "DELETE",
                  body: { ownerPin: pin },
                });
                showToast(`${device.name} removed.`);
                await refreshAllData();
              });
            },
          })
        );
      }
    }

    card.appendChild(actions);
    return card;
  }

  function renderAll() {
    if (!state.user) return;
    $("topbar-user").textContent = `${state.user.fullName} · SAMFUND GADGETS`;

    const unreadAlerts = state.alerts.filter((a) => !a.isRead).length;
    const badge = $("sidebar-alert-badge");
    badge.textContent = unreadAlerts > 9 ? "9+" : String(unreadAlerts);
    badge.classList.toggle("hidden", unreadAlerts === 0);

    // Connection pill reflects real browser connectivity
    const connPill = $("connection-pill");
    connPill.textContent = navigator.onLine ? "Online" : "Offline";
    connPill.className = navigator.onLine ? "pill pill--emerald" : "pill pill--amber";

    // Dashboard stats
    const locatedCount = state.devices.filter((d) => d.hasRealGpsFix).length;
    const score = computeSecurityScore();
    $("dash-score").textContent = String(score);
    $("stat-devices").textContent = String(state.devices.length);
    $("stat-located").textContent = String(locatedCount);
    $("stat-alerts").textContent = String(unreadAlerts);
    $("stat-pin").textContent = state.user.hasCustomPin ? "Protected" : "Unset";

    $("dash-status-heading").textContent = state.devices.some((d) => d.status === "STOLEN")
      ? "Recovery Mode Active"
      : state.devices.length === 0
      ? "Register Your First Device"
      : score >= 80
      ? "Strong Protection"
      : "Complete Setup for Full Protection";
    $("dash-status-sub").textContent = `${state.devices.length} registered device(s) · ${locatedCount} verified GPS fix(es) · ${unreadAlerts} unread alert(s)`;

    // Dashboard devices
    const dashDevices = $("dashboard-devices-list");
    clearNode(dashDevices);
    if (!state.devices.length) {
      dashDevices.appendChild(
        el("div", { className: "card empty-state" }, [
          el("h3", { text: "No Devices Registered Yet" }),
          el("p", { className: "muted", text: "Add this browser or pair a phone with explicit consent. We never display sample or emulator devices." }),
          el("button", { className: "btn btn--primary", type: "button", text: "Register Device", onClick: () => setRoute("devices") }),
        ])
      );
    } else {
      state.devices.slice(0, 4).forEach((d) => dashDevices.appendChild(renderDeviceCard(d, false)));
    }

    // Dashboard alerts preview
    const dashAlerts = $("dashboard-alerts-list");
    clearNode(dashAlerts);
    if (!state.alerts.length) {
      dashAlerts.appendChild(el("div", { className: "card muted", text: "No security alerts yet." }));
    } else {
      state.alerts.slice(0, 3).forEach((a) => dashAlerts.appendChild(renderAlertCard(a, true)));
    }

    // Managed devices
    const managed = $("managed-devices-list");
    clearNode(managed);
    if (!state.devices.length) {
      managed.appendChild(el("div", { className: "card muted", text: "Register this browser or enter a pairing code above." }));
    } else {
      state.devices.forEach((d) => managed.appendChild(renderDeviceCard(d, true)));
    }

    // Pairing box
    if (state.activePairing) {
      $("active-pair-box").classList.remove("hidden");
      $("active-pair-code").textContent = state.activePairing.code;
      $("active-pair-meta").textContent =
        state.activePairing.status === "CLAIMED"
          ? `Connected: ${state.activePairing.claimedDeviceName || "Device"} granted explicit consent.`
          : `Expires ${formatTime(state.activePairing.expiresAt)} · Single-use code`;
    } else {
      $("active-pair-box").classList.add("hidden");
    }

    // Locate screen
    renderLocateScreen();

    // History screen
    const histList = $("history-list");
    clearNode(histList);
    if (!state.history.length) {
      histList.appendChild(
        el("div", { className: "card empty-state" }, [
          el("h3", { text: "No Verified Location History Yet" }),
          el("p", { className: "muted", text: "Open Locate & Maps and capture a real browser GPS fix to build your history." }),
        ])
      );
    } else {
      state.history.forEach((item) => {
        const mapsUrl = buildGoogleMapsUrl(item.latitude, item.longitude);
        histList.appendChild(
          el("article", { className: "card" }, [
            el("div", { className: "row-between" }, [
              el("div", {}, [
                el("strong", { text: item.deviceName }),
                el("div", { className: "device-card__meta", text: `${formatTime(item.recordedAt)} · ±${Math.round(item.accuracyMeters)}m · ${item.networkType}` }),
              ]),
              el("a", {
                className: "btn btn--outline btn--sm",
                href: mapsUrl,
                target: "_blank",
                rel: "noopener noreferrer",
                text: "Maps",
              }),
            ]),
            el("div", { className: "device-card__coords", text: formatCoords(item.latitude, item.longitude) }),
          ])
        );
      });
    }

    // Alerts screen
    const alertsList = $("alerts-list");
    clearNode(alertsList);
    if (!state.alerts.length) {
      alertsList.appendChild(el("div", { className: "card muted", text: "No security alerts recorded." }));
    } else {
      state.alerts.forEach((a) => alertsList.appendChild(renderAlertCard(a, false)));
    }

    // Profile form
    $("profile-display-name").textContent = state.user.fullName;
    $("profile-display-email").textContent = state.user.email;
    if (document.activeElement?.closest("#profile-form") === null) {
      $("prof-name").value = state.user.fullName || "";
      $("prof-phone").value = state.user.phoneNumber || "";
      $("prof-em-name").value = state.user.emergencyContactName || "";
      $("prof-em-phone").value = state.user.emergencyContactPhone || "";
      $("prof-history-enabled").checked = Boolean(state.user.historyEnabled);
      $("prof-alerts-enabled").checked = Boolean(state.user.alertsEnabled);
      $("prof-lowbat-enabled").checked = Boolean(state.user.lowBatteryAlerts);
    }
  }

  function renderAlertCard(alert, compact) {
    const sevCls =
      alert.severity === "CRITICAL"
        ? "pill pill--coral"
        : alert.severity === "WARNING"
        ? "pill pill--amber"
        : "pill pill--sky";
    const card = el("article", { className: "card" }, [
      el("div", { className: "row-between" }, [
        el("span", { className: sevCls, text: alert.severity }),
        el("small", { className: "muted", text: formatRelative(alert.createdAt) }),
      ]),
      el("h4", { text: alert.isRead ? alert.title : `● ${alert.title}` }),
      el("p", { className: "muted", text: alert.description }),
    ]);
    if (!compact) {
      const actions = el("div", { className: "action-row" });
      if (!alert.isRead) {
        actions.appendChild(
          el("button", {
            className: "btn btn--outline btn--sm",
            type: "button",
            text: "Mark Read",
            onClick: async () => {
              await api(`/api/alerts/${alert.id}/read`, { method: "POST" });
              await refreshAllData();
            },
          })
        );
      }
      actions.appendChild(
        el("button", {
          className: "btn btn--ghost btn--sm",
          type: "button",
          text: "Delete",
          onClick: async () => {
            await api(`/api/alerts/${alert.id}`, { method: "DELETE" });
            await refreshAllData();
          },
        })
      );
      card.appendChild(actions);
    }
    return card;
  }

  function renderLocateScreen() {
    const empty = $("locate-empty");
    const workspace = $("locate-workspace");
    const select = $("locate-device-select");
    clearNode(select);

    if (!state.devices.length) {
      empty.classList.remove("hidden");
      workspace.classList.add("hidden");
      return;
    }

    empty.classList.add("hidden");
    workspace.classList.remove("hidden");
    state.devices.forEach((d) => {
      const opt = el("option", { value: d.id, text: `${d.name} (${d.id})` });
      if (d.id === state.selectedDeviceId) opt.selected = true;
      select.appendChild(opt);
    });

    const device = getSelectedDevice();
    if (!device) return;
    state.selectedDeviceId = device.id;

    const pill = statusPillInfo(device.status);
    $("locate-device-name").textContent = device.name;
    $("locate-device-meta").textContent = `${device.model} · ID: ${device.id} · ${device.consentVerified ? "Consent Verified" : "Consent Revoked"}`;
    const statusPill = $("locate-status-pill");
    statusPill.textContent = pill.label;
    statusPill.className = pill.cls;

    const isShared = device.role === "SHARED_REPORTER";
    const capturedTs = device.gpsCapturedAt || device.lastSeenAt;
    const hasCoords = Boolean(device.hasRealGpsFix && device.latitude !== null && device.longitude !== null);
    $("locate-coords").textContent = hasCoords ? formatCoords(device.latitude, device.longitude) : "Not acquired yet";
    $("locate-accuracy").textContent = hasCoords ? `±${Math.round(device.accuracyMeters || 0)}m` : "N/A";
    $("locate-updated").textContent = capturedTs ? `${formatRelative(capturedTs)} · ${formatTime(capturedTs)}` : "Never";
    $("locate-battery").textContent =
      device.batteryPercent !== null ? `${device.batteryPercent}%${device.isCharging ? " (Charging)" : ""}` : "Unavailable";

    $("btn-open-gmaps").disabled = !hasCoords;
    $("btn-share-whatsapp").disabled = !hasCoords;
    $("btn-copy-coords").disabled = !hasCoords;
    $("btn-toggle-lock").classList.toggle("hidden", isShared);
    $("btn-open-stolen").classList.toggle("hidden", isShared);
    $("btn-toggle-lock").textContent = device.isLocked ? "Clear Lock Flag (PIN)" : "Flag Lock Request (PIN)";

    const frame = $("google-maps-frame");
    const placeholder = $("map-empty-state");
    if (hasCoords) {
      const embedUrl = `https://maps.google.com/maps?q=${encodeURIComponent(
        `${device.latitude.toFixed(6)},${device.longitude.toFixed(6)}`
      )}&z=15&output=embed`;
      if (frame.getAttribute("src") !== embedUrl) {
        frame.setAttribute("src", embedUrl);
      }
      frame.classList.remove("hidden");
      placeholder.classList.add("hidden");
    } else {
      frame.removeAttribute("src");
      frame.classList.add("hidden");
      placeholder.classList.remove("hidden");
    }
  }

  function buildGoogleMapsUrl(lat, lng) {
    return `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(`${Number(lat).toFixed(6)},${Number(lng).toFixed(6)}`)}`;
  }

  function buildWhatsAppShareUrl(device) {
    const coords = formatCoords(device.latitude, device.longitude);
    const mapsUrl = buildGoogleMapsUrl(device.latitude, device.longitude);
    const text = [
      "SAMFUND PHONE GUARD — Verified GPS Location",
      `Device: ${device.name} (${device.id})`,
      `Status: ${device.status}`,
      `Coordinates: ${coords}`,
      `Accuracy: ±${Math.round(device.accuracyMeters || 0)}m`,
      `Updated: ${formatTime(device.lastSeenAt)}`,
      `Google Maps: ${mapsUrl}`,
    ].join("\n");
    return `https://wa.me/?text=${encodeURIComponent(text)}`;
  }

  function requestOwnerPin(title, desc, onAuthorized) {
    state.pinModalCallback = onAuthorized;
    $("pin-modal-title").textContent = title;
    $("pin-modal-desc").textContent = desc;
    $("pin-modal-input").value = "";
    setError("pin-modal-error", "");
    $("pin-modal").classList.remove("hidden");
    setTimeout(() => $("pin-modal-input").focus(), 50);
  }

  function closePinModal() {
    state.pinModalCallback = null;
    $("pin-modal").classList.add("hidden");
  }

  async function captureRealBrowserGps() {
    const device = getSelectedDevice();
    if (!device) return;
    setError("locate-error", "");

    if (!navigator.geolocation) {
      setError("locate-error", "This browser does not support GPS Geolocation.");
      return;
    }
    if (!navigator.onLine) {
      setError("locate-error", "You appear to be offline. Connect to the internet to save your verified GPS fix.");
      return;
    }
    const isSecure = window.isSecureContext || location.hostname === "localhost" || location.hostname === "127.0.0.1";
    if (!isSecure) {
      setError("locate-error", "Browser GPS requires HTTPS. Open SAMFUND PHONE GUARD over a secure HTTPS URL.");
      return;
    }

    const btn = $("btn-request-gps");
    btn.disabled = true;
    btn.textContent = "Requesting Real GPS Fix...";

    try {
      const pos = await new Promise((resolve, reject) => {
        navigator.geolocation.getCurrentPosition(resolve, reject, {
          enableHighAccuracy: true,
          timeout: 15000,
          maximumAge: 0,
        });
      });

      const bat = await readBrowserBattery();
      const res = await api(`/api/devices/${encodeURIComponent(device.id)}/location`, {
        method: "POST",
        body: {
          latitude: pos.coords.latitude,
          longitude: pos.coords.longitude,
          accuracyMeters: pos.coords.accuracy || 10,
          capturedAt: pos.timestamp,
          source: "Browser Geolocation API",
          networkType: readNetworkType(),
          batteryPercent: bat ? bat.batteryPercent : null,
          isCharging: bat ? bat.isCharging : false,
        },
      });
      showToast(`Verified GPS saved (±${Math.round(res.device.accuracyMeters)}m).`);
      await refreshAllData();
    } catch (err) {
      let message = err.message || "Unable to read GPS location.";
      if (err && typeof err.code === "number") {
        if (err.code === 1) {
          message = "Location permission denied. Allow location access in your browser settings and try again.";
        } else if (err.code === 2) {
          message = "GPS position unavailable. Make sure Location Services are turned on and try again.";
        } else if (err.code === 3) {
          message = "GPS request timed out. Move near a window or outdoors and try again.";
        }
      }
      setError("locate-error", message);
    } finally {
      btn.disabled = false;
      btn.textContent = "Request Real GPS Location";
    }
  }

  function setupPwaInstall() {
    const isStandalone = window.matchMedia("(display-mode: standalone)").matches || window.navigator.standalone === true;
    const isIos = /iPhone|iPad|iPod/i.test(navigator.userAgent || "");
    const installBtns = [$("landing-install-btn"), $("sidebar-install-btn"), $("topbar-install-btn")].filter(Boolean);

    function revealInstallButtons(show) {
      installBtns.forEach((b) => b.classList.toggle("hidden", !show));
    }

    if (!isStandalone && isIos) {
      revealInstallButtons(true);
    }

    window.addEventListener("beforeinstallprompt", (event) => {
      event.preventDefault();
      state.deferredInstallPrompt = event;
      if (!isStandalone) revealInstallButtons(true);
    });

    installBtns.forEach((btn) => {
      btn.addEventListener("click", async () => {
        if (state.deferredInstallPrompt) {
          state.deferredInstallPrompt.prompt();
          const result = await state.deferredInstallPrompt.userChoice;
          if (result.outcome === "accepted") {
            showToast("SAMFUND PHONE GUARD installed on your home screen.");
          }
          state.deferredInstallPrompt = null;
          revealInstallButtons(false);
        } else if (isIos) {
          $("ios-install-modal").classList.remove("hidden");
        } else {
          showToast("Use your browser menu → Install App or Add to Home Screen.");
        }
      });
    });

    $("ios-install-close").addEventListener("click", () => $("ios-install-modal").classList.add("hidden"));

    if ("serviceWorker" in navigator) {
      navigator.serviceWorker.register("/sw.js").catch(() => {
        // Non-blocking in restricted preview contexts
      });
    }
  }

  function bindEvents() {
    // Landing CTAs
    $("landing-login-btn").addEventListener("click", () => openAuth("login"));
    $("hero-signin-btn").addEventListener("click", () => openAuth("login"));
    $("landing-register-btn").addEventListener("click", () => openAuth("register"));
    $("hero-start-btn").addEventListener("click", () => openAuth("register"));
    $("privacy-start-btn").addEventListener("click", () => openAuth("register"));
    $("auth-back-landing").addEventListener("click", () => showView("landing"));

    // Auth tabs & form
    $("tab-login").addEventListener("click", () => setAuthMode("login"));
    $("tab-register").addEventListener("click", () => setAuthMode("register"));

    $("auth-form").addEventListener("submit", async (e) => {
      e.preventDefault();
      setError("auth-error", "");
      const email = $("auth-email").value.trim();
      const password = $("auth-password").value;
      const submitBtn = $("auth-submit-btn");
      submitBtn.disabled = true;

      try {
        if (state.authMode === "register") {
          const fullName = $("auth-name").value.trim();
          const phoneNumber = $("auth-phone").value.trim();
          const ownerPin = $("auth-pin").value.trim();
          const res = await api("/api/auth/register", {
            method: "POST",
            body: { fullName, email, phoneNumber, password, ownerPin },
          });
          state.token = res.token;
          state.user = res.user;
          showToast("Account created securely.");
        } else {
          const res = await api("/api/auth/login", {
            method: "POST",
            body: { email, password },
          });
          state.token = res.token;
          state.user = res.user;
          showToast(`Welcome back, ${res.user.fullName}.`);
        }
        $("auth-password").value = "";
        $("auth-pin").value = "";
        showView("app");
        await refreshAllData();

        const params = new URLSearchParams(window.location.search);
        const pairCode = params.get("pair");
        if (pairCode) {
          setRoute("devices");
          $("pair-tab-join").click();
          $("pair-code-input").value = pairCode.toUpperCase();
        } else {
          setRoute("dashboard");
        }
      } catch (err) {
        setError("auth-error", err.message);
      } finally {
        submitBtn.disabled = false;
      }
    });

    // Navigation buttons
    document.querySelectorAll("[data-route]").forEach((btn) => {
      btn.addEventListener("click", () => setRoute(btn.dataset.route));
    });
    document.querySelectorAll("[data-goto]").forEach((btn) => {
      btn.addEventListener("click", () => setRoute(btn.dataset.goto));
    });

    // Sign out
    const handleLogout = async () => {
      try {
        if (state.token) await api("/api/auth/logout", { method: "POST" });
      } catch {
        // Ignore network errors during sign-out
      }
      clearSession();
      showView("landing");
      showToast("Signed out safely.");
    };
    $("sidebar-logout-btn").addEventListener("click", handleLogout);
    $("profile-logout-btn").addEventListener("click", handleLogout);

    // Locate controls
    $("locate-device-select").addEventListener("change", (e) => {
      state.selectedDeviceId = e.target.value;
      setError("locate-error", "");
      renderLocateScreen();
    });
    $("btn-request-gps").addEventListener("click", captureRealBrowserGps);
    $("btn-open-gmaps").addEventListener("click", () => {
      const device = getSelectedDevice();
      if (!device || !device.hasRealGpsFix) return;
      window.open(buildGoogleMapsUrl(device.latitude, device.longitude), "_blank", "noopener,noreferrer");
    });
    $("btn-share-whatsapp").addEventListener("click", () => {
      const device = getSelectedDevice();
      if (!device || !device.hasRealGpsFix) return;
      window.open(buildWhatsAppShareUrl(device), "_blank", "noopener,noreferrer");
    });
    $("btn-copy-coords").addEventListener("click", async () => {
      const device = getSelectedDevice();
      if (!device || !device.hasRealGpsFix) return;
      const coords = formatCoords(device.latitude, device.longitude);
      try {
        await navigator.clipboard.writeText(coords);
        showToast(`Copied coordinates: ${coords}`);
      } catch {
        showToast(`Coordinates: ${coords}`);
      }
    });
    $("btn-toggle-lock").addEventListener("click", () => {
      const device = getSelectedDevice();
      if (!device) return;
      const nextLocked = !device.isLocked;
      requestOwnerPin(
        nextLocked ? "Authorize Remote Lock Request" : "Clear Remote Lock Request",
        `Enter your private 4-digit Owner PIN for ${device.name}.`,
        async (pin) => {
          await api(`/api/devices/${encodeURIComponent(device.id)}`, {
            method: "PATCH",
            body: { isLocked: nextLocked, ownerPin: pin },
          });
          showToast(nextLocked ? "Lock request queued." : "Lock request cleared.");
          await refreshAllData();
        }
      );
    });

    // Stolen report modal
    $("btn-open-stolen").addEventListener("click", () => {
      const device = getSelectedDevice();
      if (!device) return;
      $("stolen-date").value = new Date().toISOString().slice(0, 10);
      $("stolen-area").value = device.hasRealGpsFix ? formatCoords(device.latitude, device.longitude) : "";
      $("stolen-phone").value = state.user?.emergencyContactPhone || state.user?.phoneNumber || "";
      $("stolen-pin").value = "";
      setError("stolen-error", "");
      $("stolen-modal").classList.remove("hidden");
    });
    $("stolen-cancel").addEventListener("click", () => $("stolen-modal").classList.add("hidden"));
    $("stolen-form").addEventListener("submit", async (e) => {
      e.preventDefault();
      const device = getSelectedDevice();
      if (!device) return;
      setError("stolen-error", "");
      try {
        const res = await api("/api/stolen-reports", {
          method: "POST",
          body: {
            deviceId: device.id,
            incidentDateLabel: $("stolen-date").value,
            lastSeenArea: $("stolen-area").value.trim(),
            policeReportNumber: $("stolen-police").value.trim(),
            contactPhone: $("stolen-phone").value.trim(),
            details: $("stolen-details").value.trim(),
            ownerPin: $("stolen-pin").value.trim(),
          },
        });
        $("stolen-modal").classList.add("hidden");
        showToast(`Case ${res.report.referenceCode} filed.`);
        await refreshAllData();
      } catch (err) {
        setError("stolen-error", err.message);
      }
    });

    // Register current browser device
    const info = detectBrowserInfo();
    $("detected-browser-label").textContent = `Detected real browser: ${info.model} (${info.manufacturer})`;
    $("register-device-form").addEventListener("submit", async (e) => {
      e.preventDefault();
      setError("reg-dev-error", "");
      try {
        const res = await api("/api/devices/register", {
          method: "POST",
          body: {
            name: $("reg-dev-name").value.trim(),
            imeiLastFour: $("reg-dev-imei").value.trim(),
            consentConfirmed: $("reg-dev-consent").checked,
            ...info,
          },
        });
        $("register-device-form").reset();
        state.selectedDeviceId = res.device.id;
        showToast(`Registered ${res.device.name} (${res.device.id}).`);
        await refreshAllData();
      } catch (err) {
        setError("reg-dev-error", err.message);
      }
    });

    // Pairing tabs & actions
    $("pair-tab-gen").addEventListener("click", () => {
      $("pair-tab-gen").classList.add("active");
      $("pair-tab-join").classList.remove("active");
      $("pair-gen-panel").classList.remove("hidden");
      $("pair-join-form").classList.add("hidden");
    });
    $("pair-tab-join").addEventListener("click", () => {
      $("pair-tab-join").classList.add("active");
      $("pair-tab-gen").classList.remove("active");
      $("pair-join-form").classList.remove("hidden");
      $("pair-gen-panel").classList.add("hidden");
    });
    $("btn-gen-pair-code").addEventListener("click", async () => {
      try {
        const res = await api("/api/devices/pairing-code", {
          method: "POST",
          body: { controllerLabel: `${state.user?.fullName || "Owner"}'s Console` },
        });
        state.activePairing = { ...res, status: "OPEN" };
        renderAll();
        showToast(`Pairing code ${res.code} generated.`);
      } catch (err) {
        showToast(err.message);
      }
    });
    $("btn-copy-pair-code").addEventListener("click", async () => {
      if (!state.activePairing) return;
      try {
        await navigator.clipboard.writeText(state.activePairing.code);
        showToast("Pairing code copied.");
      } catch {
        showToast(`Code: ${state.activePairing.code}`);
      }
    });
    $("btn-share-pair-wa").addEventListener("click", () => {
      if (!state.activePairing) return;
      const link = `${window.location.origin}/?pair=${encodeURIComponent(state.activePairing.code)}`;
      const msg = `SAMFUND PHONE GUARD Device Pairing\nCode: ${state.activePairing.code}\nOpen to connect with your explicit consent:\n${link}`;
      window.open(`https://wa.me/?text=${encodeURIComponent(msg)}`, "_blank", "noopener,noreferrer");
    });
    $("pair-join-form").addEventListener("submit", async (e) => {
      e.preventDefault();
      setError("pair-join-error", "");
      try {
        const res = await api("/api/devices/pair", {
          method: "POST",
          body: {
            code: $("pair-code-input").value.trim(),
            name: $("pair-dev-name").value.trim(),
            consentConfirmed: $("pair-consent-check").checked,
            ...info,
          },
        });
        $("pair-join-form").reset();
        showToast(`Connected ${res.device.name} with explicit consent.`);
        await refreshAllData();
      } catch (err) {
        setError("pair-join-error", err.message);
      }
    });

    // History & alerts
    $("btn-clear-history").addEventListener("click", () => {
      requestOwnerPin("Clear Verified Location History", "Enter your private 4-digit Owner PIN to permanently delete saved GPS records.", async (pin) => {
        await api("/api/location-history", { method: "DELETE", body: { ownerPin: pin } });
        showToast("Location history cleared.");
        await refreshAllData();
      });
    });
    $("btn-read-all-alerts").addEventListener("click", async () => {
      try {
        await api("/api/alerts/read-all", { method: "POST" });
        await refreshAllData();
      } catch (err) {
        showToast(err.message);
      }
    });

    // Profile & PIN change
    $("profile-form").addEventListener("submit", async (e) => {
      e.preventDefault();
      try {
        const res = await api("/api/profile", {
          method: "PUT",
          body: {
            fullName: $("prof-name").value.trim(),
            phoneNumber: $("prof-phone").value.trim(),
            emergencyContactName: $("prof-em-name").value.trim(),
            emergencyContactPhone: $("prof-em-phone").value.trim(),
            historyEnabled: $("prof-history-enabled").checked,
            alertsEnabled: $("prof-alerts-enabled").checked,
            lowBatteryAlerts: $("prof-lowbat-enabled").checked,
          },
        });
        state.user = res.user;
        showToast("Profile and security settings saved.");
        renderAll();
      } catch (err) {
        showToast(err.message);
      }
    });

    $("pin-change-form").addEventListener("submit", async (e) => {
      e.preventDefault();
      setError("pin-change-error", "");
      try {
        await api("/api/security/pin", {
          method: "PUT",
          body: {
            currentPin: $("pin-current").value.trim(),
            newPin: $("pin-new").value.trim(),
          },
        });
        $("pin-change-form").reset();
        showToast("Private Owner PIN updated.");
        await refreshAllData();
      } catch (err) {
        setError("pin-change-error", err.message);
      }
    });

    // PIN verification modal
    $("pin-modal-cancel").addEventListener("click", closePinModal);
    $("pin-modal-form").addEventListener("submit", async (e) => {
      e.preventDefault();
      setError("pin-modal-error", "");
      const pin = $("pin-modal-input").value.trim();
      const cb = state.pinModalCallback;
      if (!cb) return;
      try {
        await cb(pin);
        closePinModal();
      } catch (err) {
        setError("pin-modal-error", err.message);
      }
    });

    // Real online/offline events
    window.addEventListener("online", () => renderAll());
    window.addEventListener("offline", () => renderAll());
  }

  function boot() {
    bindEvents();
    setupPwaInstall();
    setTimeout(() => {
      $("splash-screen").classList.add("hidden");
      showView("landing");
    }, 350);
  }

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", boot);
  } else {
    boot();
  }
})();
