# Fracker Client
Fabric client mod for Minecraft 26.2. Push to GitHub, open the Actions tab, download the jar from the finished build.

## Credits
Text uses the Inter typeface (SIL Open Font License 1.1, see `src/main/resources/assets/fracker/font/OFL-Inter.txt`).

## 0.4.0
- Minimap: coordinates can be switched off (Settings > Minimap), up to 88x88 cells, slope + water-depth shading, smooth scrolling.
- Menus: gradient windows with a drifting glow, sliding tab highlight, springy switches, button press/hover/ripple animations, open and close animations, smooth scrolling.
- Menu music: `assets/fracker/sounds/menu_music.ogg` plays on the menus and fades out in worlds (Settings > Audio).
- Performance: cached lists, text and totals; cheap HUD shapes; minimap terrain sampling is capped per tick and refreshes less often while stationary; menu glow data is reused; price file saved on a background thread; one-click FPS boost (Settings > Performance).
