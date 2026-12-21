// Search and filter on the front page. Without JavaScript every mod is simply listed.
const search = document.getElementById("search"), buttons = [...document.querySelectorAll(".tools button")];
let kind = "";

function show() {
  const words = search.value.toLowerCase().split(/\s+/).filter(Boolean);
  let found = 0;
  for (const mod of document.querySelectorAll(".grid li")) {
    const match = (!kind || mod.dataset.kind === kind) && words.every(w => mod.dataset.words.includes(w));
    mod.hidden = !match;
    if (match) found++;
  }
  document.getElementById("none").hidden = found > 0;
}

search.oninput = show;
for (const button of buttons)
  button.onclick = () => {
    kind = button.dataset.kind;
    for (const b of buttons) b.setAttribute("aria-pressed", b === button);
    show();
  };
document.querySelector(".tools").hidden = false;
show(); // the browser may have kept an old search after going back
