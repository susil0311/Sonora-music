// Native buttons cannot navigate or trigger an Android app link.
document.querySelectorAll('button[data-coming-soon]').forEach(function (button) {
  const label = Array.from(button.childNodes);
  let reset;
  button.addEventListener('click', function () {
    clearTimeout(reset);
    button.textContent = 'Coming soon';
    reset = setTimeout(function () {
      button.textContent = '';
      label.forEach(function (node) { button.appendChild(node); });
    }, 2500);
  });
});
