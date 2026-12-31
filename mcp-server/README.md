# KaizerHUD Studio Unified MCP Server (`kaizer-studio-mcp`)

Zero-dependency Node.js (`>= 18`) Model Context Protocol (MCP) stdio server for **KaizerHUD Studio** — supporting **HUD Studio, GUI Studio, Dialogue Studio and Tooltip Studio**, a **Creative Art Engine** (so AI designs from scratch in any aesthetic instead of copying templates), and a **Real-Time Live Bridge** to watch AI build inside your open window.

## Requirements

- **Node.js 18+** (uses built-in Node standard modules only — no `npm install` needed).

## Quick Setup

Add the server to your MCP client configuration (replace `<path-to-KaizerHUD-Studio>` with your local path, or open **Help > Connect AI (MCP)…** inside the desktop app for a 1-click copy):

```json
{
  "mcpServers": {
    "kaizer-studio": {
      "command": "node",
      "args": [
        "<path-to-KaizerHUD-Studio>/mcp-server/index.mjs"
      ]
    }
  }
}
```

**New to it?** The wiki page [MCP & AI Assistants](https://github.com/tomzangsad/KaizerHUD-Studio/wiki/MCP-AI-Assistants) has setup steps for Claude (Desktop and Code), Google Antigravity, Gemini CLI and Cursor, plus copy-paste starter prompts (EN + TH).

### Real-Time Live Mode vs Offline Fallback

- **Live Mode (KaizerHUD Studio open):** The desktop app runs a localhost RPC bridge on `127.0.0.1` (`mcp_bridge.json` with a per-launch random Bearer token). Every `hud_*`, `gui_*`, `studio_*`, and `art_*` call updates the open Canvas immediately with element highlight pulses, toast feedback, and `Ctrl+Z` Undo support.
- **Offline Fallback (App closed):** Reads and writes directly to `projects/` (HUD), `gui_projects/` (GUI), `dlg_projects/` (Dialogue) and `tooltip_projects/` (Tooltip).

## Tool Categories

### 1. Studio Live & Vision (`studio_*`)
- `studio_status` — Inspect live connection, active workspace (`hud`, `gui`, `dlg`, `tt`, `j2b`), open project, active group/menu, and selection
- `studio_switch_workspace` — Switch live window between `hud`, `gui`, `dlg` and `tt`
- `studio_capture_preview` — Capture a real-time PNG screenshot of the open HUD, GUI page, dialogue or tooltip for visual AI inspection, drawn as the app shows it. `values` = what the server would answer (placeholders, permissions, variables), `hover` = the button under the cursor, `menu_id`, `edition` (tooltips: `view: "all"` = Java, Bedrock PC and phone)
- `studio_layout_helper` — Align, distribute, stack, mirror, or snap elements to grid
- `studio_undo` / `studio_redo` / `studio_save`

### 2. Creative Art Engine (`art_*` — Design From Scratch in Any Style)
- `art_render_svg` — Render arbitrary AI-authored SVG markup (gradients, paths, glows, ornaments) to PNG via WebView Canvas
- `art_draw_pixel_art` — Palette + character-grid pixel art with mirror symmetry, auto-outline, and integer scale
- `art_compose_layers` — Procedural RGBA layer composer (`chamfer_rect`, `rounded_rect`, `linear_gradient`, `radial_glow`, `border[cyber_brackets|ornate_corners|bevel|double]`, `scanlines`, `texture_noise`, `gems`, `drop_shadow`, etc.)
- `art_generate_bar_set` — Custom 17-frame (`0..16`) HUD status bar generator (horizontal/vertical, chamfer/slanted/segmented + status variants)
- `art_generate_animation` — Multi-frame flipbook animation generator (`pulse_glow`, `shimmer_sweep`, `spin_gem`, `flicker_flame`, `scan_radar`, or custom frames)
- `art_generate_widgets` — Custom `256×256` Bedrock `widgets.png` hotbar generator
- `art_import_file` — Import local `.png`/`.webp`/`.jpg` into HUD or GUI
- `art_generate_ui_kit` themes: `bedrock_ore` (the new Bedrock UI look, same as GUI Studio's UI Presets), `dark_fantasy`, `cyberpunk`, `anime_glass`, `cozy_pixel`, `esports_minimal`, `parchment_rpg`

### 2b. Pixel Studio for AI (`pixel_*` — layered pixel art, works offline)
The same picture model as the app's **Pixel Studio** (layers × frames, up to 512×512, 16 layers, 32 frames). Pictures placed by AI keep their layers, so the user can double-click them in the HUD (or use **Edit pixels** in GUI Studio / **Draw…** in Dialogue Studio) and keep drawing.
- `pixel_canvas` — `create` (blank, a starter: `bar_fill`, `bar_track`, `heart`, `gem`, `icon_frame`, `crosshair`, `panel`, `button`, `slot`, or an existing picture: `from` a data URL, PNG file, HUD element, GUI image / element or dialogue slot), `list`, `get` (zoomed preview image), `duplicate`, `delete`, `rename`, `resize`, `scale`
- `pixel_draw` — many operations per call, each returns a preview image: `pixels`, `pencil` (pixel-perfect), `line` (`clean`: equal 1:1 / 1:2 / 1:3 steps), `rect` (radius), `ellipse` / `circle`, `fill`, `gradient` (steps / dither / smooth), `text` (built-in 3×5 pixel font + outline), `grid` (ASCII stamp), `paste`, `erase`, `shade`, `outline` (flat or selective), `bevel`, `shadow`, `replace`, `adjust` (hue / saturation / brightness / contrast), `symmetric`, `flip`, `rotate`, `offset` (wrap, for tile seams), `select` (rect / colour / drawn / invert). Every op takes `layer`, `frame`, `color`, `color2`, `size`, `round`, `mirror_x`, `mirror_y`, `pattern: "dither"`; locked layers keep their see-through pixels
- `pixel_layers` — layers (`add`, `duplicate`, `delete`, `rename`, `visible`, `opacity`, `lock`, `move`, `merge_down`, `flatten`) and frames (`frame_add`, `frame_copy`, `frame_delete`, `frame_move`, `fps`)
- `pixel_palette` — `ramp` (hue-shifted shades of one colour), `presets`, `analyze`, `starters`
- `pixel_review` — pixel-art check: colour count for the size, near-duplicate shades, half see-through edge pixels, lone pixels, doubled corners, missing outline on small icons; score + fixes + preview
- `pixel_place` — `hud_image` (animated when 2+ frames), `hud_bar` (cut into 16 fill steps, also custom PAPI bars), `hud_element` (replace an image / bar picture), `gui_image`, `gui_element`, `dlg_texture` (`dialogueBg`, `portraitFrame`, `avatar`, `nameplate`, `answerBg`), `tt_icon` / `tt_frame` (a tooltip `block`), `tt_background`; `canvas_ids` places a set at once
- `pixel_studio` (app open) — `open`: show canvases in the app's Pixel Studio as tabs for the user to keep drawing; `read`: bring the user's open drawing back as canvases
- Prompt: `draw_pixel_art` (what, where, style)

### Design brief (ask the user before building)
- `gui_design_brief` — asks the user what they want before a menu or HUD is designed: purpose, style, mood, main colour, layout density, size, Java / Bedrock, animation and notes. It returns a **spec**: `art_generate_ui_kit` arguments, layout plan, typography, motion and next steps.
  - **Form:** when the client supports MCP **elicitation** (`capabilities.elicitation`, protocol `2025-06-18`), the server shows the user a form (`elicitation/create`) and returns `status: "ready"`.
  - **Chat:** otherwise (or with `ask: "chat"`), it returns `status: "needs_answers"` with the questions. The AI asks them in one message, then calls again with `answers` (free text such as `"cyber punk"`, `"#ff4499"` or `"big"` is understood).
  - Answers already given are not asked again. `ask_all: false` asks only purpose and style, and `ask: "none"` fills in defaults.
  - The instructions and the `build_menu` / `redesign_polish` / `build_hud_theme` prompts call it first whenever the style was not given.

### 3. HUD Studio (`hud_*`)
- `hud_list_projects`, `hud_get_project`, `hud_create_project`, `hud_open_project`, `hud_delete_project`
- `hud_manage_group` (`list`, `add`, `select`, `rename`, `delete`)
- `hud_add_element`, `hud_update_element`, `hud_delete_element`, `hud_batch_elements`
- `hud_inspect_budget` (Multi-Bank Title byte check across 1–8 banks), `hud_validate`, `hud_preview_code` (`ui/hud_screen.json` + `config.yml`), `hud_export_pack` (`output.zip` or `development_resource_packs` sync)

### 4. GUI Studio (All 17 Original Tools + Live Upgrades)
- `list_projects`, `get_project`, `create_project`, `delete_project`, `gui_open_project`, `gui_open_menu`
- `list_menus`, `get_menu`, `upsert_menu`, `delete_menu`
- `add_element`, `gui_batch_elements`, `update_element`, `delete_element`, `gui_set_animation` — a batch is done as a whole or refused, and the error names the wrong entry: `{ "op": "update", "id": "buy", "props": { "label": "Buy" } }`. Pictures that are not placed yet stay until the user saves in the app
- `link_menus`, `get_ui_flow`, `generate_panel_image`, `add_image_from_file`, `validate_project`, `export_plugin_yaml`
- `gui_group` — group elements: one set of PAPI visibility conditions for all of them, `repeat` a group as a list / grid with `{i}` (create / update / ungroup / list)
- `gui_review_menu` — design review of a page: text that may not fit, dead / overlapping / tiny buttons, things off the page, pages nothing opens or with no way out
- `gui_live` — KaizerLive Sync through the open GUI Studio: `status`, `push_draft` (testers only), `open_in_game`, `pull`, `publish` (needs `confirm: true` after the user agreed)
- `assets_list_custom` — items of ItemsAdder, Nexo, Oraxen and CraftEngine that were imported in the app

`export_plugin_yaml` and `validate_project` run GUI Studio's own exporter and checks (`studio_export.mjs` loads `ui/js/guistudio/gs_model.js` / `gs_export.js`; the app bundles them as `studio_js/`), so the YAML is the same as Export in the app.

### 5. Dialogue Studio (`dlg_*`)
- `dlg_list_projects`, `dlg_get_project`, `dlg_create_project` (empty or from a bundled example), `dlg_delete_project`, `dlg_open_project`
- `dlg_list_examples`, `dlg_apply_example` — 6 ready-made dialogue projects (quest giver, shopkeeper, story chain, sci-fi terminal, warlock, fisher), each in a different theme
- `dlg_set_layout` — arrange a dialogue freely: ready-made layouts (`classic`, `bubble`, `novel`, `subtitle`, `card`), then position and size of every piece (live)
- `dlg_set_style` — theme (6 built-in procedural themes), colors, sounds, settings, speaker, namespace, dialogue id
- `dlg_manage_page` (`add`/`update`/`delete`/`rename`/`reorder` — rename re-points all links automatically), `dlg_manage_answer` (choices with `goto`, `condition` perm/PAPI, `reply`, `sound`, `actions`), `dlg_link_pages` (`goto` chains or choice links)
- `dlg_validate` — same checks as the Studio export dialog (duplicate ids, broken links, unreachable pages, empty text)
- `dlg_export` — full bundle zip (KaizerCore `dialogues/<id>.yml` + Bedrock `.mcpack` + Java pack) via Rust codegen; needs the desktop app running, but works for any saved project (no need to open it in the editor)

Dialogue projects live in `dlg_projects/` next to `gui_projects/` (env `KAIZER_DLG_PROJECTS_DIR`). Edits inside the open Dialogue Studio window apply through the same render + autosave path as manual editing, and offline edits write the same JSON files directly.

### 6. Tooltip Studio (`tt_*`)
- `tt_reference` — templates, blocks with all their fields, themes, frames, icons, placeholders, and the cast modes and skills of MMOItems, MythicCrucible, ExecutableItems, EcoItems and MyItems
- `tt_list_projects`, `tt_get_project`, `tt_create_project` (from one of 34 templates, empty, or JSON), `tt_open_project`, `tt_delete_project`
- `tt_set_style` (theme, frame, size, colours), `tt_set_item` (id, name, material, which items show it, placeholders), `tt_set_rpg` (item file with stats, lore and abilities, an Ability Card for each)
- `tt_edit_blocks` — add, update, delete, move, duplicate, clear; many at once, all or nothing
- `tt_review` — cut or overlapping text, contrast, height on phones, live values without a source or that Java cannot show, more than 16 live lines, double modes and ids; score + a fix for each
- `tt_export` — one .zip with the Java pack, Bedrock `.mcpack`, `tooltips.yml` and item files (needs the app open)
- Prompt: `build_tooltip` (item, style, many)

Every tool except `tt_open_project`, `tt_export` and the preview also works with the app closed (`tooltip_projects/`, env `KAIZER_TT_PROJECTS_DIR`). In the open app each call is one Undo step and the tab stays unsaved until `studio_save`. Templates, layout and edits are the app's own files (`ui/js/tooltip_model.js`, `ui/js/tooltip_ops.js`; bundled as `studio_js/`). One tooltip for many items: [docs/TOOLTIP_MANY_ITEMS_TH.md](../docs/TOOLTIP_MANY_ITEMS_TH.md) (Thai).

### Instructions & Prompts
- On `initialize` the server sends **instructions** (ask with `gui_design_brief` first when the purpose or style is unknown → build → `gui_review_menu` → `studio_capture_preview` → fix; groups for shared conditions, repeat for lists, cooldowns, bars and countdowns; ask before publishing).
- **Prompts:** `build_menu` (kind, style), `review_menu` (menu_id), `redesign_polish` (menu_id, theme), `build_hud_theme` (theme), `draw_pixel_art` (what, where, style), `vip_section` (condition), `build_tooltip` (item, style, many). If style / theme is left empty, they ask the user through `gui_design_brief`.

## Verification

```bash
node mcp-server/test.mjs
node mcp-server/test_gui_types.mjs          # GUI element-type drift regression (control/map)
node mcp-server/test_tooltips.mjs           # Tooltip Studio tools, every template
node tests/studio_export.test.mjs        # GUI Studio export snapshots (template sets) + groups, repeat, components, conditions, {bar:}/{countdown:}
node tests/studio_export.test.mjs --update   # after an intended change to the exported YAML
```
