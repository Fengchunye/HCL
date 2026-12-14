(function () {
  var settings = {};
  try {
    settings = JSON.parse(localStorage.getItem("hcm.settings.v1") || "{}") || {};
  } catch (error) {
    settings = {};
  }
  var themes = ["light", "dark", "system"];
  var accents = ["sea", "grass", "diamond", "amethyst", "lava", "sakura"];
  var pref = themes.indexOf(settings.theme) >= 0 ? settings.theme : "system";
  var accent = accents.indexOf(settings.accent) >= 0 ? settings.accent : "sea";
  var dark = pref === "dark" || (
    pref === "system" &&
    window.matchMedia &&
    window.matchMedia("(prefers-color-scheme: dark)").matches
  );
  var root = document.documentElement;
  root.dataset.themePref = pref;
  root.dataset.theme = dark ? "dark" : "light";
  root.dataset.accent = accent;
})();
