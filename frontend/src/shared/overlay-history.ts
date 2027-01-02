// Full-screen layers that Back closes (the full player, its queue, the phone's
// playlists page): opening one adds a history entry with the same address and its
// name in history.state.overlays; the layers on screen always follow that list.
// So Back closes the top one, and coming back to an entry that had one shows it
// again (a playlist opened from the playlists page: Back is the list).
type SetOpen = (open: boolean) => void;

const layers = new Map<string, { isOpen: () => boolean; setOpen: SetOpen }>();

const listed = (): string[] => {
  const list: unknown = history.state && history.state.overlays;
  return Array.isArray(list) ? list.filter((n): n is string => typeof n === 'string') : [];
};

// history.go() answers later: a second tap on ⌄ (or Escape again) before it does
// would go back once more and leave the page itself.
let going = false;
let goingTimer: ReturnType<typeof setTimeout> | undefined;
function settled(): void { going = false; clearTimeout(goingTimer); }
function goBack(steps: number): void {
  going = true;
  goingTimer = setTimeout(settled, 1000); // no popstate came: do not stay shut
  history.go(-steps);
}

export function registerOverlay(name: string, isOpen: () => boolean, setOpen: SetOpen): void {
  layers.set(name, { isOpen, setOpen });
}

/** Make the layers match the history entry we are on. */
export function syncOverlays(): void {
  const names = listed();
  for (const [name, layer] of layers) {
    const want = names.includes(name);
    if (layer.isOpen() !== want) layer.setOpen(want);
  }
}

export function openOverlay(name: string): void {
  if (going) return;
  const names = listed();
  if (names.includes(name)) { syncOverlays(); return; }
  history.pushState({ ...(history.state || {}), overlays: [...names, name] }, '', window.location.href);
  syncOverlays();
}

/** Close a layer (and whatever is over it), as Back would. */
export function closeOverlay(name: string): void {
  if (going) return;
  const names = listed();
  const at = names.indexOf(name);
  if (at >= 0) goBack(names.length - at);
  else layers.get(name)?.setOpen(false);
}

/** Leave every layer, then go on (navigate): the way back does not pass them again. */
export function leaveOverlays(then: () => void): void {
  if (going) return;
  const names = listed();
  if (!names.length) { then(); return; }
  window.addEventListener('popstate', () => setTimeout(then, 0), { once: true });
  goBack(names.length);
}

/** Once at start-up: a reload opens the page itself, not the layer that was over it. */
export function setupOverlays(): void {
  if (listed().length) history.replaceState({ ...history.state, overlays: undefined }, '');
  window.addEventListener('popstate', () => { settled(); syncOverlays(); });
  document.addEventListener('app:viewchange', syncOverlays);
}
