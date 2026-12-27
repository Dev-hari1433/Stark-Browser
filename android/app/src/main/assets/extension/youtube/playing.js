"use strict";

// Runs in YouTube's own world before its scripts. YouTube pauses a video as soon as it notices
// that nobody looks at the page, or that it is in a small window. Whoever leaves the browser
// while a video plays has asked the browser to go on, so the page does not hear of it.

(() => {
  if (window.rustBrowserKeepsPlaying) return;
  Object.defineProperty(window, "rustBrowserKeepsPlaying", { value: true });

  // --- What the page can ask ---

  Object.defineProperties(document, {
    hidden: { configurable: true, get: () => false },
    visibilityState: { configurable: true, get: () => "visible" },
    hasFocus: { configurable: true, writable: true, value: () => true },
  });

  // --- What the page is told ---

  /** Whether the user is somewhere else: at home, in another app, or in the browser's own menus. */
  let isAway = false;
  const isWhole = (event) => event.target === window || event.target === document;
  // First in line, because the page has not run yet.
  for (const name of ["visibilitychange", "webkitvisibilitychange", "freeze"]) {
    window.addEventListener(name, (event) => event.stopImmediatePropagation(), true);
  }
  window.addEventListener("blur", (event) => {
    // Fields for text lose the focus, too, and the page has to know that.
    if (!isWhole(event)) return;
    isAway = true;
    event.stopImmediatePropagation();
  }, true);
  window.addEventListener("focus", (event) => { if (isWhole(event)) isAway = false; }, true);

  // --- What the page does nevertheless ---

  // The buttons of the notification and of the small window arrive through these.
  let wished = -Infinity;
  const session = window.MediaSession?.prototype;
  const setHandler = session?.setActionHandler;
  if (setHandler) {
    session.setActionHandler = function (action, handler) {
      const heard = typeof handler !== "function" ? handler : function (...details) {
        wished = Date.now();
        return handler.apply(this, details);
      };
      return setHandler.call(this, action, heard);
    };
  }
  const WISH = 1000;
  const media = window.HTMLMediaElement?.prototype;
  const pause = media?.pause;
  if (pause) {
    media.pause = function () {
      const isAsked = window.navigator?.userActivation?.isActive || Date.now() - wished < WISH;
      // At its end, a video makes room for the next one.
      if (isAway && !isAsked && !this.ended && !this.paused && !this.muted) return undefined;
      return pause.call(this);
    };
  }

  // --- Switches of its player ---

  // Each of them pauses a video in a small window for another reason.
  const BLOCKING = /\b(html5_picture_in_picture_blocking_\w+)=true/g;
  function allowSmallWindow() {
    const configs = window.ytcfg?.get?.("WEB_PLAYER_CONTEXT_CONFIGS");
    for (const config of Object.values(configs ?? {})) {
      const flags = config?.serializedExperimentFlags;
      if (typeof flags === "string") config.serializedExperimentFlags = flags.replace(BLOCKING, "$1=false");
    }
  }
  const tryToAllow = () => { try { allowSmallWindow(); } catch { /* Then it has none. */ } };
  // They come with one of the first scripts, and the player with a later one.
  document.addEventListener("load", (event) => { if (event.target?.tagName === "SCRIPT") tryToAllow(); }, true);
  document.addEventListener("DOMContentLoaded", tryToAllow, true);

  // Asks "Are you still watching?" when nobody has touched the page for long.
  setInterval(() => { if ("_lact" in window) window._lact = Date.now(); }, 5 * 60 * 1000);
})();
