/**
 * Big font: large capital letters for texts and button labels, with placeholders like any other text.
 *
 * Bedrock has such a font built in (MinecraftTen). Java gets it in the exported pack: the letters of
 * "MC Ten Lowercase Alt" (Patred, CC BY-SA, FontStruct 2177473, ui/fonts/mc-ten-lowercase-alt.ttf) at their own
 * size, one texture pixel for one pixel of the font. A capital is 10 of them high, and 7 GUI px in a menu at
 * size 1, like a capital of the normal font. Small letters show the capital, as on Bedrock.
 */
(function () {
    'use strict';
    const GS = window.GS = window.GS || {};

    const FIRST = 32, LAST = 126, COLS = 16;
    const CAP = 10, CELL = 13;      // texture px: a capital, and a row of the sheet (3 px below the base line)
    const EM = 13;                  // font px per em
    const CREDIT = 'Big font: "MC Ten Lowercase Alt" by Patred, CC BY-SA 3.0 - https://fontstruct.com/fontstructions/show/2177473';

    /** How far the characters 32..126 move the text on, in font px (KaizerCore aligns texts with it) */
    const WIDTHS = [5, 4, 8, 10, 8, 10, 8, 4, 6, 6, 6, 7, 4, 8, 4, 10, 8, 6, 8, 8, 10, 8, 8, 8, 8, 8, 4, 4, 8, 8, 8, 8, 11, 8, 8, 8, 8, 8, 8, 8, 8, 4, 8, 8, 7, 11, 9, 8, 8, 9, 8, 8, 8, 8, 8, 11, 8, 8, 8, 6, 10, 6, 8, 8, 4, 8, 8, 8, 8, 8, 8, 8, 8, 4, 8, 8, 7, 11, 9, 8, 8, 9, 8, 8, 8, 8, 8, 11, 8, 8, 8, 8, 4, 8, 10];
    /** The sheet: 16 characters a row, white on nothing */
    const SHEET =
        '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' +
        'gg==';

    function rows() {
        const out = [];
        for (let c = FIRST; c <= LAST; c += COLS) {
            let s = '';
            // an empty cell is U+0000; the space has its own provider
            for (let k = 0; k < COLS; k++) s += c + k > LAST || c + k === 32 ? '\u0000' : String.fromCharCode(c + k);
            out.push(s);
        }
        return out;
    }

    const usedBy = (e) => !e.hidden && ((e.type === 'text' && e.font === 'big') || (e.type === 'button' && e.labelFont === 'big'));
    const inProject = (p) => p.menus.some(m => m.elements.some(usedBy));

    /** Files of the Java pack: assets/<ns>/font/big.json and its picture */
    function javaFiles(ns) {
        return [
            { path: `assets/${ns}/textures/gui/kz_big.png`, base64: SHEET },
            {
                path: `assets/${ns}/font/big.json`,
                text: JSON.stringify({
                    providers: [
                        { type: 'space', advances: { ' ': WIDTHS[0] } },
                        { type: 'bitmap', file: `${ns}:gui/kz_big.png`, ascent: CAP, height: CELL, chars: rows() },
                        // letters it does not have (Thai, accents) come from the game's own font
                        { type: 'reference', id: 'minecraft:default' }
                    ]
                }, null, 2) + '\n'
            }
        ];
    }

    GS.BigFont = { WIDTHS, CREDIT, javaFiles, usedBy, inProject, /** CSS px at size 1: a capital is 7 px high */ cssSize: 7 * EM / CAP };
})();
