let toastTimer = null;

export function showToast(message, { type = "info", duration = 2800 } = {}) {
  const element = document.getElementById("toast");
  if (!element) return;
  clearTimeout(toastTimer);
  element.textContent = message;
  element.classList.toggle("is-error", type === "error");
  element.classList.add("is-visible");
  toastTimer = setTimeout(() => {
    element.classList.remove("is-visible");
  }, duration);
}

export function openDialog(dialog) {
  if (!dialog) return;
  if (dialog.open) return;
  if (typeof dialog.showModal === "function") dialog.showModal();
  else dialog.setAttribute("open", "");
}

export function closeDialog(dialog) {
  if (!dialog) return;
  if (typeof dialog.close === "function") {
    if (dialog.open) dialog.close();
  } else {
    dialog.removeAttribute("open");
  }
}

export function setupDialogDismiss(root = document) {
  root.addEventListener("click", (event) => {
    const closer = event.target.closest?.("[data-close-dialog]");
    if (closer) {
      closeDialog(closer.closest("dialog"));
      return;
    }
    if (event.target instanceof HTMLDialogElement && event.target.open) {
      const rect = event.target.getBoundingClientRect();
      const inside =
        event.clientX >= rect.left &&
        event.clientX <= rect.right &&
        event.clientY >= rect.top &&
        event.clientY <= rect.bottom;
      if (!inside) closeDialog(event.target);
    }
  });
}
