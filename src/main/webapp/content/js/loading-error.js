// Script esterno (non inline) per rispettare la CSP di produzione `script-src 'self'` (B4).
/* global window, document */
// show an error message if the app loading takes more than 4 sec
window.onload = function () {
  setTimeout(showError, 4000);
};
function showError() {
  const errorElm = document.getElementById('jhipster-error');
  if (errorElm?.style) {
    errorElm.style.display = 'block';
  }
}
