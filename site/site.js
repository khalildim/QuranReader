// The page works without this script: download links then open the latest GitHub release.
const REPO = "khalildim/QuranReader";

const appWindow = document.querySelector(".window");
for (const input of document.querySelectorAll("input[name=theme]")) {
  if (input.checked) appWindow.dataset.theme = input.value;
  input.addEventListener("change", () => { appWindow.dataset.theme = input.value; });
}

const ayahs = document.querySelectorAll("[data-ayah]");
for (const button of ayahs) {
  button.addEventListener("click", () => {
    const number = button.dataset.ayah;
    for (const other of ayahs) other.setAttribute("aria-pressed", String(other === button));
    for (const text of document.querySelectorAll("[data-tafsir]")) text.hidden = text.dataset.tafsir !== number;
    document.querySelector("[data-current]").textContent = number;
    const panel = document.querySelector(".tafsir");
    if (matchMedia("(max-width: 48rem)").matches) panel.scrollIntoView({ block: "center" });
  });
}

// Listening preview. It is silent, and each ayah's time comes from its length.
const player = document.querySelector(".player");
{
  const verses = [...player.querySelectorAll(".verse")], bars = [...player.querySelectorAll(".segments b")];
  const play = player.querySelector("[data-play]"), repeat = player.querySelector(".repeat");
  const lengths = verses.map(verse => 1400 + verse.textContent.length * 42);
  let current = 0, elapsed = 0, last = 0, frame = 0, playing = false;
  const speed = () => Number(player.querySelector("input[name=speed]:checked").value);
  const draw = () => bars.forEach((bar, index) => {
    bar.style.transform = `scaleX(${index < current ? 1 : index > current ? 0 : Math.min(1, elapsed / lengths[current])})`;
  });
  const go = next => {
    const from = verses[current], to = verses[next];
    current = next;
    elapsed = 0;
    if (from === to) return;
    from.classList.remove("on");
    to.classList.add("on");
    player.dispatchEvent(new CustomEvent("versechange", { detail: { from, to } }));
  };
  const setPlaying = value => {
    playing = value;
    play.textContent = value ? play.dataset.pauseLabel : play.dataset.playLabel;
    cancelAnimationFrame(frame);
    if (value) { last = performance.now(); frame = requestAnimationFrame(tick); }
  };
  const tick = now => {
    if (!playing) return;
    // A background tab pauses frames; do not jump ahead when it returns.
    elapsed += Math.min(100, Math.max(0, now - last)) * speed();
    last = now;
    if (elapsed >= lengths[current]) {
      if (repeat.getAttribute("aria-pressed") === "true") elapsed = 0;
      else if (current < verses.length - 1) go(current + 1);
      else { elapsed = lengths[current]; setPlaying(false); }
    }
    draw();
    if (playing) frame = requestAnimationFrame(tick);
  };
  play.addEventListener("click", () => {
    if (!playing && current === verses.length - 1 && elapsed >= lengths[current]) go(0);
    setPlaying(!playing);
  });
  repeat.addEventListener("click", () => repeat.setAttribute("aria-pressed", String(repeat.getAttribute("aria-pressed") !== "true")));
  player.querySelector(".controls").hidden = false;
}

// The player widget slides out of its drawn screen and back.
const tab = document.querySelector(".tab");
tab.addEventListener("click", () => {
  const folded = tab.parentElement.classList.toggle("folded");
  tab.setAttribute("aria-expanded", String(!folded));
  tab.setAttribute("aria-label", folded ? tab.dataset.show : tab.dataset.hide);
});

if (/Android|iPhone|iPad|iPod/i.test(navigator.userAgent)) document.querySelector(".mobile-note").hidden = false;

async function latestRelease() {
  const key = "latest-release";
  try {
    const saved = JSON.parse(sessionStorage.getItem(key));
    if (saved && Date.now() - saved.at < 600000) return saved.release;
  } catch { /* Storage can be unavailable; ask GitHub instead. */ }
  const response = await fetch(`https://api.github.com/repos/${REPO}/releases/latest`);
  if (!response.ok) throw new Error(`GitHub answered ${response.status}`);
  const { tag_name, published_at, assets } = await response.json();
  const release = {
    version: tag_name.replace(/^v/, ""),
    date: published_at,
    assets: assets.map(({ name, size, browser_download_url }) => ({ name, size, url: browser_download_url })),
  };
  try { sessionStorage.setItem(key, JSON.stringify({ at: Date.now(), release })); } catch { /* Optional cache. */ }
  return release;
}

latestRelease().then(release => {
  const files = {
    installer: release.assets.find(file => file.name.endsWith("-Setup.exe")),
    portable: release.assets.find(file => file.name.endsWith("-windows-x64.zip")),
  };
  const arabic = document.documentElement.lang === "ar";
  const size = file => `${Math.round(file.size / 1e6)} ${arabic ? "م.ب" : "MB"}`;
  for (const [kind, file] of Object.entries(files)) {
    if (!file) continue;
    for (const link of document.querySelectorAll(`[data-asset=${kind}]`)) link.href = file.url;
    document.querySelector(`[data-size=${kind}]`).textContent = size(file);
  }
  const date = new Intl.DateTimeFormat(arabic ? "ar-u-nu-latn-ca-gregory" : "en-GB", { dateStyle: "long" }).format(new Date(release.date));
  const version = document.querySelector("[data-version]");
  version.textContent = `${version.dataset.version} ${release.version}${arabic ? "،" : ","} ${date}`;
  version.hidden = false;
  if (files.installer) {
    const note = document.querySelector("[data-release]");
    note.textContent = `${arabic ? "، " : ", "}${size(files.installer)}`;
    note.hidden = false;
  }
}).catch(() => { /* Keep the links to the release page. */ });
