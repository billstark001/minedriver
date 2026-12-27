package org.lwjgl.sdl;

/** Simulated SDL keycodes for the keyboard shortcuts and keys used by the test client. */
public final class SDLKeyboard {
  private SDLKeyboard() {}

  public static int SDL_GetKeyFromScancode(int scancode, short modifiers, boolean forEvent) {
    return switch (scancode) {
      case 4 -> 'a';
      case 26 -> 'w';
      case 40 -> '\r';
      case 41 -> 27;
      default -> 0;
    };
  }
}
