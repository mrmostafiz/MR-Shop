import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { App } from './App';
import { DesktopAuthBridge } from './components/DesktopAuthBridge';
import './index.css';

const desktopAuthState = new URLSearchParams(window.location.search).get('desktopAuthState');

if ('serviceWorker' in navigator && !desktopAuthState) {
  window.addEventListener('load', () => {
    navigator.serviceWorker.register('/sw.js').catch(() => undefined);
  });
}

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    {desktopAuthState ? <DesktopAuthBridge authState={desktopAuthState} /> : <App />}
  </StrictMode>
);
