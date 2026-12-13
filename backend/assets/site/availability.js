// Development links keep their normal labels until activated.
for (const link of document.querySelectorAll('a[href="#coming-soon"]')) {
  const label = [...link.childNodes];
  let reset;
  link.setAttribute('aria-live', 'polite');
  link.addEventListener('click', event => {
    event.preventDefault();
    clearTimeout(reset);
    link.textContent = 'Coming soon';
    reset = setTimeout(() => link.replaceChildren(...label), 2500);
  });
}
