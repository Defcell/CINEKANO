"use strict";

(() => {
  const isEnglish = document.documentElement.lang === "en";

  // Prepared Release Download Buttons
  document.querySelectorAll("[data-release-button]").forEach((btn) => {
    btn.addEventListener("click", (e) => {
      const href = btn.getAttribute("href");
      if (href && href !== "#downloads") return;
      e.preventDefault();
      const targetId = btn.getAttribute("data-hint-target");
      const hint = targetId ? document.getElementById(targetId) : null;
      const asset = btn.getAttribute("data-release-asset") || "APK";
      if (hint) {
        hint.textContent = isEnglish
          ? `${asset} will be linked here as soon as Release 2.0.0 is published.`
          : `${asset} wird hier verlinkt, sobald Release 2.0.0 veröffentlicht ist.`;
      }
    });
  });

  // Quick Search Modal
  const searchModal = document.getElementById("search-modal");
  const searchTrigger = document.getElementById("open-search");
  const searchInput = document.getElementById("search-input");
  const searchResults = document.getElementById("search-results");

  function openModal(el) {
    if (!el) return;
    el.hidden = false;
    const focusable = el.querySelector("input, button, a");
    if (focusable) focusable.focus();
  }

  function closeAllModals() {
    document.querySelectorAll(".modal-backdrop").forEach((m) => {
      m.hidden = true;
    });
  }

  const searchItems = [...document.querySelectorAll("[data-search-title]")].map((el) => ({
    title: el.getAttribute("data-search-title") || "",
    category: el.getAttribute("data-search-category") || "",
    href: el.getAttribute("data-search-href") || "#downloads",
  }));

  function renderSearch(query) {
    if (!searchResults) return;
    const q = query.trim().toLowerCase();
    const matches = searchItems.filter(
      (item) =>
        !q ||
        item.title.toLowerCase().includes(q) ||
        item.category.toLowerCase().includes(q)
    );
    searchResults.innerHTML = "";
    if (matches.length === 0) {
      const empty = document.createElement("p");
      empty.textContent = isEnglish ? "No matching entries found." : "Keine passenden Einträge gefunden.";
      empty.style.color = "#a9bbcc";
      empty.style.fontSize = "14px";
      searchResults.appendChild(empty);
      return;
    }
    matches.forEach((item) => {
      const link = document.createElement("a");
      link.className = "search-result";
      link.href = item.href;
      const strong = document.createElement("strong");
      strong.textContent = item.title;
      const span = document.createElement("span");
      span.textContent = item.category;
      link.appendChild(strong);
      link.appendChild(span);
      link.addEventListener("click", () => closeAllModals());
      searchResults.appendChild(link);
    });
  }

  if (searchTrigger) {
    searchTrigger.addEventListener("click", () => {
      renderSearch("");
      openModal(searchModal);
    });
  }

  if (searchInput) {
    searchInput.addEventListener("input", (e) => {
      renderSearch(e.target.value || "");
    });
  }

  document.querySelectorAll("[data-close-modal]").forEach((btn) => {
    btn.addEventListener("click", closeAllModals);
  });

  document.querySelectorAll(".modal-backdrop").forEach((backdrop) => {
    backdrop.addEventListener("click", (e) => {
      if (e.target === backdrop) closeAllModals();
    });
  });

  document.addEventListener("keydown", (e) => {
    if (e.key === "Escape") closeAllModals();
  });
})();
