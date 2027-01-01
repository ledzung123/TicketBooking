const message = document.querySelector('#health');
const retry = document.querySelector('#retry');
const swagger = document.querySelector('.action');
const endpoint = new URL('/actuator/health', swagger.href);
const checkOrigins = ['https://ledzung123.github.io', 'http://localhost:5173', 'http://localhost:3000'];
let activeCheck;

async function checkHealth() {
  if (activeCheck) return;
  const controller = new AbortController();
  activeCheck = controller;
  const deadline = Date.now() + 240_000;
  retry.hidden = true;
  message.dataset.state = 'checking';
  message.textContent = 'Checking the API. Render may need a few minutes to start. You can try the seat simulator while you wait.';
  try {
    while (!controller.signal.aborted && Date.now() < deadline) {
      const remaining = deadline - Date.now();
      const signal = AbortSignal.any([controller.signal, AbortSignal.timeout(Math.max(1, Math.min(15000, remaining)))]);
      try {
        const response = await fetch(endpoint, { signal, credentials: 'omit', cache: 'no-store' });
        if (response.ok && (await response.json()).status === 'UP') {
          message.dataset.state = 'up';
          message.textContent = 'API online. You can try a booking in Swagger.';
          return;
        }
      } catch {
        // Render can return a gateway error before Spring starts serving JSON.
      }
      if (controller.signal.aborted) return;
      await new Promise(resolve => setTimeout(resolve, Math.min(5000, deadline - Date.now())));
    }
    if (!controller.signal.aborted) {
      message.dataset.state = 'unknown';
      message.textContent = 'Could not confirm API availability. Try again or open Swagger directly.';
      retry.hidden = false;
    }
  } finally {
    if (activeCheck === controller) activeCheck = null;
  }
}

if (checkOrigins.includes(location.origin) && window.AbortSignal?.any && window.AbortSignal?.timeout) {
  retry.addEventListener('click', checkHealth);
  window.addEventListener('pagehide', () => {
    activeCheck?.abort();
    activeCheck = null;
  });
  window.addEventListener('pageshow', checkHealth);
}
