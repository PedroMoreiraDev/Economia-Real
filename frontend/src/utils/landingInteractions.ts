import React from 'react';

const prefersReducedMotion = (): boolean =>
  typeof window !== 'undefined' &&
  window.matchMedia('(prefers-reduced-motion: reduce)').matches;

/**
 * Atualiza variáveis CSS --mx e --my para o efeito spotlight seguir o cursor a 60fps sem re-render.
 */
export function handleSpotlightMove(e: React.MouseEvent<HTMLElement>): void {
  if (prefersReducedMotion()) return;
  const el = e.currentTarget;
  const rect = el.getBoundingClientRect();
  el.style.setProperty('--mx', `${e.clientX - rect.left}px`);
  el.style.setProperty('--my', `${e.clientY - rect.top}px`);
}

/**
 * Combina spotlight + inclinação 3D sutil (±4.5deg) seguindo o cursor no card.
 */
export function handleTiltSpotlightMove(e: React.MouseEvent<HTMLElement>, maxDeg = 4.5): void {
  if (prefersReducedMotion()) return;
  const el = e.currentTarget;
  const rect = el.getBoundingClientRect();
  const x = e.clientX - rect.left;
  const y = e.clientY - rect.top;

  el.style.setProperty('--mx', `${x}px`);
  el.style.setProperty('--my', `${y}px`);

  const px = (x / rect.width) - 0.5;
  const py = (y / rect.height) - 0.5;
  const rotateY = (px * maxDeg * 2).toFixed(2);
  const rotateX = (-py * maxDeg * 2).toFixed(2);

  el.style.setProperty('--rx', `${rotateX}deg`);
  el.style.setProperty('--ry', `${rotateY}deg`);
}

export function handleTiltSpotlightLeave(e: React.MouseEvent<HTMLElement>): void {
  const el = e.currentTarget;
  el.style.setProperty('--rx', '0deg');
  el.style.setProperty('--ry', '0deg');
}
