"use strict";

document.addEventListener("click", (event) => {
  const target = event.target.closest("[data-confirm]");
  if (!target) return;
  if (!window.confirm(target.dataset.confirm)) {
    event.preventDefault();
  }
});

for (const form of document.querySelectorAll("form[data-unlimited-toggle]")) {
  const unlimited = form.querySelector("input[name='unlimited']");
  const stock = form.querySelector("input[name='stock']");
  if (!unlimited || !stock) continue;
  const sync = () => {
    stock.disabled = unlimited.checked;
    stock.style.opacity = unlimited.checked ? ".45" : "1";
  };
  unlimited.addEventListener("change", sync);
  sync();
}

for (const button of document.querySelectorAll("[data-tag-input][data-tag-value]")) {
  button.addEventListener("click", () => {
    const input = document.getElementById(button.dataset.tagInput);
    if (!input) return;
    const tags = input.value.split(/[,，;；\n]+/).map((tag) => tag.trim()).filter(Boolean);
    const value = button.dataset.tagValue;
    if (!tags.some((tag) => tag.toLocaleLowerCase() === value.toLocaleLowerCase())) {
      tags.push(value);
      input.value = tags.join(",");
      input.dispatchEvent(new Event("change", { bubbles: true }));
    }
  });
}
