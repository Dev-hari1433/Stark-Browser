"use strict";

// Runs in every page and frame, unseen by its scripts.

const isTop = window === window.top;

// What the app hears from the page itself. Frames only talk to the background script.
let port = null;

// The engine drops what is sent before the app listens. The app says when it does.
let unsent = [];

function connect() {
  const connection = browser.runtime.connectNative("page");
  port = connection;
  unsent = [];
  connection.onMessage.addListener((message) => {
    if (port !== connection) return;
    if (message.type === "welcome" && unsent) {
      const messages = unsent;
      unsent = null;
      messages.forEach((unsentMessage) => port.postMessage(unsentMessage));
    }
    if (message.type === "fill") fill(message.on);
    if (message.type === "read") port.postMessage({ type: "html", id: message.id, html: read(message.limit) });
  });
}

if (isTop) {
  connect();
  // Going back can bring a page as it was left. The app has been listening to another one since.
  addEventListener("pageshow", ({ persisted }) => {
    if (!persisted) return;
    connect();
    sayHello();
  });
}

function tell(message) {
  if (!port) return;
  if (!unsent) port.postMessage(message);
  else if (unsent.length < 1000) unsent.push(message);
}

function read(limit) {
  const doctype = document.doctype ? new XMLSerializer().serializeToString(document.doctype) : "";
  const html = doctype + document.documentElement.outerHTML;
  return html.length <= limit ? html : null;
}

/** The size of the video that the app knows of. */
let toldVideo = null;

async function sayHello() {
  const answer = await browser.runtime.sendMessage({ type: "hello" }).catch(() => null);
  if (!answer) return null;
  tell({ type: "hello", tab: answer.tab });
  // With that, the app forgets what it knew of the page before.
  toldVideo = null;
  tellVideo();
  return answer;
}

sayHello().then((answer) => { if (answer?.scriptless) whenParsed(showNoscript); });

function whenParsed(action) {
  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", action, { once: true });
  else action();
}

// --- Pages without scripts ---

/**
 * The header that keeps the scripts out does not tell the engine to show what the page has for
 * people without them, which is only a text to it.
 */
function showNoscript() {
  for (const hidden of document.querySelectorAll("noscript")) {
    const { head, body } = new DOMParser().parseFromString(hidden.textContent, "text/html");
    const shown = document.createElement("span");
    shown.append(...head.childNodes, ...body.childNodes);
    hidden.replaceWith(shown);
  }
}

// --- Hiding what remains of ads ---

const known = new Set();
let classes = [];
let ids = [];
let timer = null;

function note(kind, name) {
  const key = kind + name;
  if (!name || known.has(key)) return;
  known.add(key);
  (kind === "." ? classes : ids).push(name);
}

function collect(element) {
  note("#", element.id);
  for (const name of element.classList) note(".", name);
}

function collectAll(root) {
  collect(root);
  for (const element of root.querySelectorAll("[id], [class]")) collect(element);
}

/** What came into the page and was not looked at yet. */
let added = [];

function send() {
  timer = null;
  const nodes = added;
  added = [];
  nodes.forEach(collectAll);
  if (!classes.length && !ids.length) return;
  browser.runtime.sendMessage({ type: "names", classes, ids }).catch(() => {});
  classes = [];
  ids = [];
}

// Between two pictures: a list of comments brings hundreds of elements at a time, just while
// someone scrolls.
const whenIdle = (action, latest) => requestIdleCallback(action, { timeout: latest });
const soon = () => { timer ??= setTimeout(whenIdle, 100, send, 200); };

function watch() {
  collectAll(document.documentElement);
  soon();
  new MutationObserver((changes) => {
    for (const { type, target, addedNodes } of changes) {
      if (type === "attributes") collect(target);
      for (const node of addedNodes) {
        if (node.nodeType === Node.ELEMENT_NODE) added.push(node);
      }
    }
    if (added.length || classes.length || ids.length) soon();
  }).observe(document, { subtree: true, childList: true, attributes: true, attributeFilter: ["class", "id"] });
}

whenParsed(watch);

// --- Rules that CSS cannot express ---

/** Text or `/expression/flags`, as filter lists write it. */
function textTest(pattern) {
  const parts = /^\/(.+)\/([imsu]*)$/.exec(pattern);
  if (!parts) return (text) => text.includes(pattern);
  const expression = new RegExp(parts[1], parts[2]);
  return (text) => expression.test(text);
}

const unquoted = (text) => text.replace(/^(["'])(.*)\1$/, "$2");

function styleTest(argument, pseudo) {
  const at = argument.indexOf(":");
  const name = argument.slice(0, at).trim();
  const wanted = argument.slice(at + 1).trim();
  const isValue = /^\/.+\/[imsu]*$/.test(wanted) ? textTest(wanted) : (value) => value === wanted;
  return (element) => isValue(getComputedStyle(element, pseudo).getPropertyValue(name));
}

/** Each step takes the elements that are left, and returns those to go on with. */
const STEPS = {
  "css-selector": (selector) => (elements) => elements.flatMap((element) => {
    if (element === document) return [...document.querySelectorAll(selector)];
    return /^\s*[>+~]|^\s/.test(selector) ? related(element, selector) : element.matches(selector) ? [element] : [];
  }),
  "has-text": (pattern) => {
    const test = textTest(pattern);
    return keep((element) => test(element.textContent));
  },
  "min-text-length": (length) => keep((element) => element.textContent.length >= Number(length)),
  "matches-path": (pattern) => (elements) => textTest(pattern)(location.pathname + location.search) ? elements : [],
  "matches-css": (argument) => keep(styleTest(argument)),
  "matches-css-before": (argument) => keep(styleTest(argument, "::before")),
  "matches-css-after": (argument) => keep(styleTest(argument, "::after")),
  "matches-attr": (argument) => {
    const [name, value] = argument.split(/=(.*)/s).map((it) => textExact(unquoted(it ?? "")));
    return keep((element) => [...element.attributes].some((it) => name(it.name) && (!argument.includes("=") || value(it.value))));
  },
  upward: (argument) => (elements) => elements.map((element) => {
    if (!/^\d+$/.test(argument)) return element.parentElement?.closest(argument);
    let found = element;
    for (let left = Number(argument); left > 0; left--) found = found?.parentElement;
    return found;
  }).filter(Boolean),
  xpath: (path) => (elements) => elements.flatMap((element) => {
    const found = document.evaluate(path, element, null, XPathResult.ORDERED_NODE_SNAPSHOT_TYPE);
    return Array.from({ length: found.snapshotLength }, (_, index) => found.snapshotItem(index)).filter((it) => it instanceof Element);
  }),
};

const keep = (test) => (elements) => elements.filter((element) => test(element));
const textExact = (pattern) => /^\/.+\/[imsu]*$/.test(pattern) ? textTest(pattern) : (text) => text === pattern;

/** What a selector such as `> a` or `+ b` finds from an element. */
function related(from, selector) {
  const mark = "data-from-here";
  from.setAttribute(mark, "");
  try {
    return [...document.querySelectorAll(`[${mark}] ${selector}`)];
  } finally {
    from.removeAttribute(mark);
  }
}

const ACTIONS = {
  remove: () => (element) => element.remove(),
  style: (style) => (element) => {
    for (const rule of style.split(";")) {
      const [name, value] = rule.split(/:(.*)/s).map((it) => it?.trim());
      // Nothing may be loaded because of a rule.
      if (name && value && !/url\(|image/i.test(value)) element.style.setProperty(name, value.replace(/\s*!important$/, ""), "important");
    }
  },
  "remove-attr": (name) => (element) => element.removeAttribute(name),
  "remove-class": (name) => (element) => element.classList.remove(name),
};
const hide = (element) => {
  if (element.style.display !== "none") element.style.setProperty("display", "none", "important");
};

let procedures = [];

function follow(rules) {
  const isFirst = !procedures.length;
  procedures = rules.flatMap((rule) => {
    try {
      const { selector, action } = JSON.parse(rule);
      const act = action ? ACTIONS[action.type]?.(action.arg) : hide;
      return act ? [{ steps: selector.map(({ type, arg }) => STEPS[type](arg)), act }] : [];
    } catch {
      return [];
    }
  });
  if (isFirst && procedures.length) whenParsed(watchProcedures);
}

function carryOut() {
  procedures = procedures.filter(({ steps, act }) => {
    try {
      const found = steps.reduce((elements, step) => elements.length ? step(elements) : [], [document]);
      for (const element of new Set(found)) if (element !== document && element !== document.documentElement) act(element);
      return true;
    } catch {
      // Something that this engine does not understand.
      return false;
    }
  });
}

function watchProcedures() {
  let waiting = false;
  let pause = 250;
  const work = () => {
    waiting = false;
    const begin = performance.now();
    carryOut();
    observer.takeRecords();
    // Where the page is long, they take their time. They may have a twentieth of it.
    pause = Math.min(2000, Math.max(250, (performance.now() - begin) * 20));
  };
  const observer = new MutationObserver(() => {
    if (waiting) return;
    waiting = true;
    // They look at a lot, so not for every single change.
    setTimeout(whenIdle, pause, work, 500);
  });
  carryOut();
  observer.observe(document, { childList: true, subtree: true });
}

browser.runtime.onMessage.addListener((message) => {
  if (message.type === "procedures") follow(message.procedures);
});

// --- What was touched ---

/** Whether something covers most of the page and shows nothing, as a trap for taps does. */
function isTrap(element) {
  const { width, height } = element.getBoundingClientRect();
  return width * height > innerWidth * innerHeight * 0.6 && !element.textContent.trim() && !element.querySelector("img, video, picture, svg, canvas");
}

const CONTROLS = "button, input, select, textarea, label, summary, option, [role], [onclick], [tabindex], a";

// Told before the page hears of it, so that the app can compare it with the windows that the
// page then wants to open.
document.addEventListener("pointerdown", (event) => {
  if (!event.isTrusted) return;
  const touched = event.composedPath().filter((it) => it instanceof Element && it !== document.body && it !== document.documentElement);
  const link = touched.find((it) => it.matches("a[href], area[href]"));
  const leads = link && !isTrap(link) && /^https?:$/.test(link.protocol) && link.href.split("#")[0] !== location.href.split("#")[0];
  const looksLike = (it) => it.matches(CONTROLS) || getComputedStyle(it).cursor === "pointer";
  const control = touched.slice(0, 8).some((it) => looksLike(it) && !isTrap(it));
  browser.runtime.sendMessage({ type: "tap", link: leads ? link.href : null, control }).catch(() => {});
}, { capture: true, passive: true });

// --- The site's icon ---

/** The best picture for a small tile: one made for home screens, or else the largest. */
function icon() {
  const links = [...document.querySelectorAll("link[rel~='icon' i], link[rel='apple-touch-icon' i], link[rel='apple-touch-icon-precomposed' i]")];
  const size = (link) => {
    if (/apple/i.test(link.rel)) return 180;
    if (link.type === "image/svg+xml" || link.sizes?.contains("any")) return 128;
    return Math.max(16, ...[...(link.sizes ?? [])].map((it) => parseInt(it, 10) || 0));
  };
  // Beyond what a tile shows, larger only means slower.
  const worth = (link) => { const it = size(link); return it > 256 ? 100 : it; };
  const best = links.filter((link) => /^https?:/.test(link.href)).sort((a, b) => worth(b) - worth(a))[0];
  return best?.href ?? new URL("/favicon.ico", location.href).href;
}

if (isTop) {
  // Not before the page itself is there.
  const report = () => browser.runtime.sendMessage({ type: "icon", icon: icon() }).catch(() => {});
  if (document.readyState === "complete") report();
  else addEventListener("load", report, { once: true });
}

// --- Skipping in a video ---

/** The video that fills the screen, or else one that plays, or the longest of those that rest. */
function currentVideo() {
  const videos = [...document.querySelectorAll("video, audio")].filter((it) => it.readyState > 0);
  const full = document.fullscreenElement;
  const inFull = videos.filter((it) => full && (it === full || full.contains(it)));
  const among = inFull.length ? inFull : videos;
  return among.find((it) => !it.paused) ?? among.filter((it) => it.currentTime > 0).sort((a, b) => b.duration - a.duration)[0];
}

browser.runtime.onMessage.addListener((message) => {
  if (message.type !== "skip") return;
  const video = currentVideo();
  if (!video) return;
  const end = Number.isFinite(video.duration) ? video.duration : Infinity;
  video.currentTime = Math.min(end, Math.max(0, video.currentTime + message.seconds));
});

// --- The small window for videos ---

/** The video that someone watches in the page itself. */
let watched = null;
/** The same in a frame, where most sites have the player of another one, with the way to it. */
let framed = null;
let filling = false;
/** What is marked while the video fills the page. */
let marked = [];

const isWatched = (video) => !video.paused && !video.muted && video.volume > 0 && video.readyState > 0 && video.videoWidth > 0
  // Not a small one at the side.
  && video.getBoundingClientRect().width >= Math.max(innerWidth / 2, 150);

/** Tells the app the size of the video, before it is left: then it is too late to ask. */
function tellVideo() {
  const { width, height } = (watched?.video.paused ? framed : null) ?? watched ?? framed ?? { width: 0, height: 0 };
  const size = `${width} ${height}`;
  if (size === (toldVideo ?? "0 0")) return;
  toldVideo = size;
  if (isTop) tell({ type: "video", width, height });
  else browser.runtime.sendMessage({ type: "video", width, height, path: pathToTop() }).catch(() => {});
}

/** The numbers of this frame and of those around it, without the page itself. */
function pathToTop() {
  const path = [];
  for (let frame = window; frame !== window.top; frame = frame.parent) path.push(browser.runtime.getFrameId(frame));
  return path;
}

function lookForVideo() {
  const found = [...document.querySelectorAll("video")].find(isWatched);
  if (found) watched = { video: found, width: found.videoWidth, height: found.videoHeight };
  // One that rests is still the one.
  else if (watched && !(watched.video.isConnected && watched.video.readyState > 0)) watched = null;
  tellVideo();
  // Another one follows in the small window.
  if (filling && found && marked[0] !== found) mark(found);
}

function mark(video) {
  marked.forEach((element) => {
    element.toggleAttribute("data-fills-window", false);
    element.toggleAttribute("data-around-video", false);
  });
  marked = [];
  for (let element = video; element; element = element.parentElement) marked.push(element);
  marked.forEach((element, index) => element.toggleAttribute(index ? "data-around-video" : "data-fills-window", true));
}

/** Lets the video cover the page, because the window is too small for anything else. */
async function fill(on) {
  if (framed && (!on || !watched || watched.video.paused)) {
    browser.runtime.sendMessage({ type: "fillFrames", on, path: framed.path }).catch(() => {});
    return cover(on, () => frameOf(framed?.path.at(-1)));
  }
  return cover(on, () => watched?.video);
}

async function cover(on, find) {
  filling = on;
  if (!on) return mark(null);
  await browser.runtime.sendMessage({ type: "fill" }).catch(() => {});
  if (filling) mark(find() ?? null);
}

const frameOf = (id) => [...document.querySelectorAll("iframe, frame")].find((it) => browser.runtime.getFrameId(it) === id);

browser.runtime.onMessage.addListener((message) => {
  if (message.type === "frameVideo" && isTop) {
    const { width, height, path } = message;
    if (width) framed = { width, height, path };
    // Another one may have begun since.
    else if (framed?.path[0] === path[0]) framed = null;
    tellVideo();
  }
  if (message.type === "fillFrames" && !isTop) {
    // Every frame on the way has to be covered by the next one, and the last by its video.
    const place = message.path.indexOf(browser.runtime.getFrameId(window));
    if (place >= 0) cover(message.on, () => place ? frameOf(message.path[place - 1]) : watched?.video);
  }
});

{
  let soonLook = null;
  const look = () => { soonLook ??= setTimeout(() => { soonLook = null; lookForVideo(); }, 100); };
  // What makes a video one that is watched may change without a word, such as its size.
  let slowLook = null;
  document.addEventListener("timeupdate", () => {
    if (!watched) slowLook ??= setTimeout(() => { slowLook = null; lookForVideo(); }, 1000);
  }, true);
  if (!isTop) {
    addEventListener("pagehide", () => {
      watched = null;
      tellVideo();
    });
  }
  // Events of media do not rise to the document, but can be caught on their way down.
  for (const name of ["playing", "pause", "volumechange", "resize", "emptied"]) document.addEventListener(name, look, true);
}

// --- Offering the reader mode ---

/** Whether most of the page is one long text, as in an article. */
function hasArticle() {
  if (location.pathname === "/") return false;
  let length = 0;
  for (const paragraph of document.querySelectorAll("p")) {
    // Hidden ones have no boxes.
    const text = paragraph.textContent.trim().length;
    if (text >= 140 && !paragraph.closest("li, nav, aside, footer") && paragraph.getClientRects().length) length += text;
    if (length >= 2000) return true;
  }
  return false;
}

if (isTop) {
  const offer = () => { if (hasArticle()) tell({ type: "article", url: location.href }); };
  if (document.readyState === "complete") offer();
  else addEventListener("load", offer, { once: true });
}

// --- For console.js ---

globalThis.reportToApp = (level, message) => tell({ type: "console", level, message: message.slice(0, 4000) });
globalThis.unreported?.forEach(([level, message]) => globalThis.reportToApp(level, message));
