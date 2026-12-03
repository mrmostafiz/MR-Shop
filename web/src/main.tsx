import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { App } from './App';
import { DesktopAuthBridge } from './components/DesktopAuthBridge';
import './index.css';

const params = new URLSearchParams(window.location.search);
let desktopAuthState = params.get('desktopAuthState');
let desktopPort = params.get('desktopPort');

if (!desktopAuthState) {
  try {
    const saved = sessionStorage.getItem('mr_shop_desktop_bridge_ctx');
    if (saved) {
      const parsed = JSON.parse(saved) as { state?: string; port?: string };
      if (parsed.state) {
        desktopAuthState = parsed.state;
        desktopPort = parsed.port ?? null;
      }
    }
  } catch {
    // Ignore malformed sessionStorage
  }
}

if ('serviceWorker' in navigator && !desktopAuthState) {
  window.addEventListener('load', () => {
    navigator.serviceWorker.register('/sw.js').catch(() => undefined);
  });
}

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    {desktopAuthState ? (
      <DesktopAuthBridge authState={desktopAuthState} desktopPort={desktopPort} />
    ) : (
      <App />
    )}
  </StrictMode>
);
