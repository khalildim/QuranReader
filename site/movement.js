// Movement built with Motion (motion.dev). The page is complete without it.
(() => {
  if (!window.Motion || matchMedia("(prefers-reduced-motion: reduce)").matches) return;
  const { animate, hover, inView, press, resize, scroll, springValue, stagger } = Motion;
  const $ = selector => document.querySelector(selector);
  const $$ = selector => [...document.querySelectorAll(selector)];
  const settle = { type: "spring", stiffness: 260, damping: 32 };
  const finePointer = matchMedia("(hover: hover) and (pointer: fine)").matches;

  // The mushaf opens on arrival. Clicking it closes or opens it again.
  const cover = $(".cover"), book = $(".book"), front = $(".front");
  const OPEN = 118;
  const angle = springValue(0, { stiffness: 38, damping: 14 });
  const turnX = springValue(8, { stiffness: 90, damping: 20 });
  const turnY = springValue(-16, { stiffness: 90, damping: 20 });
  const drawFront = () => { front.style.transform = `translateZ(4px) rotateY(${angle.get()}deg)`; };
  const drawBook = () => { book.style.transform = `rotateX(${turnX.get()}deg) rotateY(${turnY.get()}deg) rotateZ(1.5deg)`; };
  angle.on("change", drawFront);
  turnX.on("change", drawBook);
  turnY.on("change", drawBook);
  drawFront();
  let isOpen = true;
  setTimeout(() => angle.set(isOpen ? OPEN : 0), 700);
  book.classList.add("can-turn");
  book.addEventListener("click", () => { isOpen = !isOpen; angle.set(isOpen ? OPEN : 0); });

  // A gold line under the header shows how far down the page you are.
  const progress = $(".progress");
  scroll(value => { progress.style.transform = `scaleX(${value})`; });

  if (finePointer) {
    cover.addEventListener("pointermove", event => {
      const box = cover.getBoundingClientRect();
      turnX.set(8 - ((event.clientY - box.top) / box.height - .5) * 14);
      turnY.set(-16 + ((event.clientX - box.left) / box.width - .5) * 22);
    });
    cover.addEventListener("pointerleave", () => { turnX.set(8); turnY.set(-16); });
  }

  // The app window tips upright as it arrives.
  const appWindow = $(".window");
  scroll(animate(appWindow, { rotateX: [22, 0], scale: [.94, 1] }, { ease: "linear" }),
    { target: $(".window-section"), offset: ["start end", "start 0.25"] });

  // One highlight glides between ayahs, as it follows a recitation in the app.
  const list = $(".ayahs"), glide = document.createElement("li");
  glide.className = "glide";
  glide.setAttribute("role", "presentation");
  list.prepend(glide);
  list.classList.add("gliding");
  const follow = transition => {
    const row = list.querySelector("[aria-pressed=true]").parentElement;
    animate(glide, { y: row.offsetTop, height: row.offsetHeight }, transition);
  };
  follow({ duration: 0 });
  list.addEventListener("click", event => { if (event.target.closest(".ayah")) follow(settle); });
  resize(list, () => follow({ duration: 0 }));

  // In the listening preview, each ayah gives way to the next.
  $(".player").addEventListener("versechange", ({ detail: { from, to } }) => {
    from.style.visibility = "visible";
    animate(from, { opacity: [1, 0], y: [0, -36] }, { duration: .35, ease: "easeIn" })
      .then(() => { from.style.visibility = ""; });
    animate(to, { opacity: [0, 1], y: [36, 0] }, { delay: .2, type: "spring", stiffness: 140, damping: 22 });
  });

  // A gold line slides under the navigation.
  const nav = $(".bar nav"), line = document.createElement("span");
  if (finePointer) {
    line.className = "nav-line";
    nav.append(line);
    nav.classList.add("has-line");
    let shown = false;
    hover("nav a", link => {
      const place = { x: link.offsetLeft, scaleX: link.offsetWidth / 100 };
      if (!shown) animate(line, place, { duration: 0 });
      shown = true;
      animate(line, { ...place, opacity: 1 }, settle);
    });
    hover(nav, () => () => { shown = false; animate(line, { opacity: 0 }, { duration: .2 }); });
  }

  press(".button, .ribbon", element => {
    animate(element, { scale: .96 }, { duration: .12 });
    return () => animate(element, { scale: 1 }, settle);
  });

  // Each section moves once, in a way that suits what it shows.
  const once = (target, prepare, play) => {
    const element = $(target);
    if (element.getBoundingClientRect().top < innerHeight) return;
    prepare();
    const stop = inView(element, () => { stop(); play(); }, { amount: .3 });
  };
  const rules = $$(".listening dl div");
  once(".listening dl", () => rules.forEach(rule => rule.style.setProperty("--draw", 0)),
    () => animate(rules, { "--draw": [0, 1] }, { duration: .9, delay: stagger(.12), ease: [.16, 1, .3, 1] }));
  // As in the app, the reminder comes from the right.
  const popup = $(".popup");
  once(".desk", () => { popup.style.opacity = 0; },
    () => animate(popup, { opacity: [0, 1], x: [160, 0] }, { delay: .35, duration: .6, ease: [.16, 1, .3, 1] }));
  // The two pages of the download mushaf open away from the fold.
  const sheets = $$(".sheet");
  if (matchMedia("(min-width: 48.01rem)").matches) {
    const angles = document.documentElement.dir === "rtl" ? [-65, 65] : [65, -65];
    const show = (sheet, index, turn) => { sheet.style.transform = `rotateY(${angles[index] * turn}deg)`; };
    sheets.forEach((sheet, index) => { sheet.style.transformOrigin = angles[index] < 0 ? "0 50%" : "100% 50%"; });
    once(".spread", () => sheets.forEach((sheet, index) => show(sheet, index, 1)),
      () => animate(1, 0, { type: "spring", stiffness: 60, damping: 17, onUpdate: turn => sheets.forEach((sheet, index) => show(sheet, index, turn)) }));
  }
})();
