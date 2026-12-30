# KaizerMarket (`KaizerMarket-0.1.0.jar`)

[English](#english) · [ภาษาไทย](#ภาษาไทย)

## English

An addon for **KaizerCore 1.2.2+**: a market whose prices rise when players buy and fall when they sell, with a line and a candle chart. It belongs to the menu set **Stock Market** in GUI Studio (Menu from Template). KaizerCore works without it.

**Install:** the export of a page that uses the market already contains `plugins/KaizerCore/addons/KaizerMarket.jar`. By hand: put the jar in that folder and restart. Needs Vault and an economy plugin (EssentialsX, CMI …).

**Settings:** `plugins/KaizerCore/addons/kaizer_market/config.yml`: goods with their base price and depth (how many units double the price), what the market keeps on a sale, how fast prices go back. `/kcore reload` reads it again.

| In a menu | |
|---|---|
| `market:select:<good>`, `market:select:r1` | choose a good, or the one in row 1 of the list |
| `market:qty:<n>`, `market:range:1h\|24h\|7d`, `market:page:next\|prev` | amount, time of the chart, page of the list |
| `market:buy`, `market:sell`, `market:sell:all` | trade |
| `{market_name}`, `{market_price}`, `{market_change}`, `{market_have}`, `{market_balance}` … | values of the chosen good |
| `{market_curve}`, `{market_candles}` | the charts (Insert → Add-on piece…) |

Build: `mvn -f plugins/KaizerCore/pom.xml install`, then `mvn -f plugins/KaizerMarket/pom.xml package`. The jar the app puts into exports is `ui/addons/KaizerMarket.jar`: copy the new one there after a change.

## ภาษาไทย

addon ของ **KaizerCore 1.2.2+**: ตลาดที่ราคาขึ้นเมื่อมีคนซื้อและลงเมื่อมีคนขาย มีกราฟเส้นและแท่งเทียน ใช้คู่กับชุดเมนู **Stock Market** ใน GUI Studio (Menu from Template) ไม่ลงก็ใช้ KaizerCore ได้ปกติ

**ติดตั้ง:** ถ้า export หน้าที่ใช้ตลาด จะมี `plugins/KaizerCore/addons/KaizerMarket.jar` ติดไปให้แล้ว ถ้าวางเอง ให้ใส่ jar ในโฟลเดอร์นั้นแล้วรีสตาร์ท ต้องมี Vault กับปลั๊กอินเงิน (EssentialsX, CMI ฯลฯ)

**ตั้งค่า:** `plugins/KaizerCore/addons/kaizer_market/config.yml` มีรายการสินค้า ราคาตั้งต้น ความลึกของตลาด ส่วนต่างตอนขาย และความเร็วที่ราคากลับสู่ปกติ แก้แล้วพิมพ์ `/kcore reload`
