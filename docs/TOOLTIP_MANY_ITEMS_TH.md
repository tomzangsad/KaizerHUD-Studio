# ใช้ Tooltip ใบเดียวกับหลายไอเท็ม

ทำการ์ดใน Tooltip Studio (แท็บ **TT**) แค่ใบเดียว แล้วให้ไอเท็มหลายชิ้นใช้ร่วมกัน โดยชื่อและค่าพลังบนการ์ดเปลี่ยนตามไอเท็มแต่ละชิ้นเอง

หลักการมี 2 ส่วน:

1. **ช่องค่าสด** บนการ์ด เช่น `{name}` `{damage}` แทนการพิมพ์ชื่อหรือตัวเลขตายตัว
2. **กติกาจับคู่** บอก KaizerCore ว่าไอเท็มไหนบ้างใช้การ์ดใบนี้

---

## ขั้นที่ 1 ทำการ์ดให้ใช้ร่วมกันได้

ที่แท็บ **Item** เปิดหัวข้อ **{ } Custom Variables & Preview** พิมพ์ชื่อแล้วกด **+ Add** ใส่ Source ตามตาราง แล้วเอา `{ชื่อ}` ไปพิมพ์ในบล็อก

| พิมพ์ในบล็อก | Source ที่ใส่ | แสดงอะไร |
|---|---|---|
| `{name}` | `MMO:NAME` | ชื่อของไอเท็มชิ้นนั้น **ใช้ได้กับไอเท็มทุกปลั๊กอิน** |
| `{lore1}` `{lore2}` … | `MMO:LORE_1` `MMO:LORE_2` … | lore ทีละบรรทัด **ใช้ได้กับไอเท็มทุกปลั๊กอิน** |
| `{tier}` `{type}` | `MMO:TIER` `MMO:ITEM_TYPE` | ระดับและชนิด (MMOItems) |
| `{damage}` `{crit}` `{speed}` | `MMO:ATTACK_DAMAGE` `MMO:CRITICAL_STRIKE_CHANCE` `MMO:ATTACK_SPEED` | ค่าพลัง (MMOItems) |
| `{ab1}` `{ab1_cd}` | `MMO:ABILITY_1` `MMO:ABILITY_1_CD` | สกิลที่ 1 และคูลดาวน์ (MMOItems) |
| `%player_level%` | ไม่ต้องเพิ่ม พิมพ์ในบล็อกได้เลย | PlaceholderAPI ของผู้เล่นที่เห็นไอเท็ม |

ตัวอย่างการ์ด:

- **Header** Title = `{name}` Subtitle = `{tier} · {type}`
- **Big Stats** = `{damage}` / `{crit}%` / `{speed}`
- **Words / Lore** = `{lore1}` ขึ้นบรรทัดใหม่ `{lore2}`

### ต้องรู้ก่อน

- **รูปไอคอนเป็นรูปเดียวกันทุกชิ้น** เพราะรูปถูกฝังไว้ในการ์ดตอน export ถ้าใช้หลายไอเท็ม ให้ตั้ง Header → Icon → Layout เป็น **No Icon** หรือใช้รูปกลางๆ เช่น ดาวหรือตราเซิร์ฟ
- **ภาษาไทยต้องใช้โปรแกรม v1.3.0 ขึ้นไป** (export ใหม่) เลือกตัวอักษรได้ที่แท็บ Style → **Thai Font** ส่วนค่าสดภาษาไทยบน Java เช่นชื่อไอเท็มไทยใน `{name}` ต้องมี **KaizerCore 1.2.0 ขึ้นไป** ด้วย
- ค่าสดบน Java แสดงได้เฉพาะอังกฤษ ไทย ตัวเลข และเครื่องหมายทั่วไป ภาษาอื่นและอีโมจิจะหาย
- **Bedrock แสดงค่าสดได้ไม่เกิน 16 ช่องต่อการ์ด** (1 บรรทัดที่มี `{...}` หรือ `%...%` = 1 ช่อง) ช่องที่เกินจะไม่ขึ้น และแต่ละช่องยาวได้ประมาณ 44 ตัวอักษรอังกฤษ หรือ 14 ตัวอักษรไทย
- ไอเท็มที่ไม่มีค่านั้นจะแสดง `0` (ตัวเลข) หรือเว้นว่าง (ข้อความ) ถ้าไอเท็มต่างกันมาก แยกเป็น 2 ใบจะสวยกว่า
- เผื่อความกว้างให้ชื่อที่ยาวที่สุด

---

## ขั้นที่ 2 บอกว่าไอเท็มไหนใช้การ์ดนี้

### แบบง่าย: ตั้งในโปรแกรม (MMOItems)

แท็บ **Item → RPG Item Plugin** ช่อง **Match Existing MMOItems** ใส่ได้ 1 กติกาต่อการ์ด แต่ 1 กติกาครอบคลุมได้หลายไอเท็ม

| ใส่ | ใครได้การ์ดนี้ |
|---|---|
| `LEGENDARY` | ทุกไอเท็มระดับ LEGENDARY |
| `SWORD:` (มี `:` ต่อท้าย) | ดาบทุกเล่มของ MMOItems |
| `SWORD:FIRE_BLADE` | ชิ้นเดียว |

แล้วกด **Export** วางไฟล์ลงเซิร์ฟตามปกติ จบ

### แบบเต็ม: เพิ่มกติกาเองใน `tooltips.yml`

ใช้เมื่ออยากรวมไอเท็มที่ไม่ได้อยู่ระดับเดียวกัน หรือไอเท็มจากหลายปลั๊กอิน

เปิด `plugins/KaizerCore/tooltips.yml` แล้วเพิ่มกติกาได้ไม่จำกัด โดยทุกข้อชี้ไปที่ `card` เดียวกัน (ชื่อ card = **ID** ของ tooltip ในโปรแกรม):

```yaml
auto-detect-tooltip-style: true
auto-detect-full-card-fonts: true

rules:
  # ดาบพิเศษชิ้นนี้ใช้การ์ดของตัวเอง (เจาะจงกว่า ต้องอยู่บนสุด)
  - name: fire_blade
    match:
      mmoitems_type: "SWORD"
      mmoitems_id: "FIRE_BLADE"
    card: "fire_blade_card"

  # MMOItems ระดับ LEGENDARY ทุกชิ้น
  - name: all_legendary
    match:
      mmoitems_tier: "LEGENDARY"
    card: "shared_card"

  # MMOItems ชนิด BOW ระดับ EPIC เท่านั้น (ต้องตรงทุกบรรทัดใน match)
  - name: epic_bows
    match:
      mmoitems_type: "BOW"
      mmoitems_tier: "EPIC"
    card: "shared_card"

  # ไอเท็มทุกชิ้นของ MythicMobs / MythicCrucible (ไม่ใส่ nbt_value = มี tag นี้ก็พอ)
  - name: all_mythic
    match:
      nbt_key: "MYTHIC_TYPE|mythicmobs:item"
    card: "shared_card"

  # ไอเท็มที่ใช้ item_model นี้
  - name: ruby_sword
    match:
      item_model: "myitems:ruby_sword"
    card: "shared_card"

  # ไอเท็มอะไรก็ได้ที่ใน lore มีคำนี้ ใช้ได้กับทุกปลั๊กอิน
  - name: by_lore
    match:
      lore_contains: "Season 4"
    card: "shared_card"

  # ดาบเนเธอไรต์ทุกเล่ม รวมของธรรมดา
  - name: all_netherite_swords
    match:
      material: "NETHERITE_SWORD"
    card: "shared_card"
```

บันทึกแล้วสั่ง `/kcore reload` ไม่ต้อง export ใหม่

**กติกาการอ่าน**

- อ่านจากบนลงล่าง **ข้อแรกที่ตรงชนะ** เอาข้อที่เจาะจงไว้บน ข้อที่กว้างไว้ล่าง
- ใน `match` เดียวกันต้องตรง **ทุกบรรทัด** ถ้าอยากได้ "อย่างใดอย่างหนึ่ง" ให้แยกเป็นคนละข้อ
- ไม่สนตัวพิมพ์เล็กใหญ่

> **สำรองกติกาที่เพิ่มเองไว้เสมอ** ไฟล์ Export มี `tooltips.yml` มาด้วย ถ้าวางทับ กติกาที่เขียนเพิ่มจะหาย

### ไม่รู้ว่าไอเท็มมี tag อะไร

ถือไอเท็มแล้วสั่ง:

```
/data get entity @s SelectedItem
```

- เจอ `"minecraft:item_model": "myitems:ruby_sword"` → ใช้ `item_model`
- เจอชื่ออื่นใน `minecraft:custom_data` ที่ค่าเป็นข้อความ → ใส่ชื่อนั้นใน `nbt_key` และค่าใน `nbt_value`
- ถ้าซ้อนอยู่ข้างใน เช่น `custom_data: {abc: {id: "x"}}` ใช้จุดคั่น: `nbt_key: "abc.id"`

---

## ขั้นที่ 3 ค่าเฉพาะชิ้น (ถ้าต้องการ)

อยากให้บางชิ้นมีข้อความพิเศษ เช่น จำนวนที่ฆ่าหรือชื่อเจ้าของ ให้ใส่ `{kills}` ไว้บนการ์ด แล้วถือไอเท็มสั่ง:

```
/kcore tooltip kills 120
```

ค่านี้ติดกับไอเท็มชิ้นนั้นชิ้นเดียว และชนะค่าอื่นทั้งหมด

- `/kcore tooltip` ดูค่าที่ตั้งไว้ในไอเท็มที่ถือ
- `/kcore tooltip kills` ลบค่านั้น
- `/kcore tooltip for <ผู้เล่น> kills 120` สั่งจาก console หรือปลั๊กอินอื่น

---

## ลองให้แน่ใจ

1. ทดสอบใน **Survival** ในช่องเก็บของโหมด Creative บน Java การ์ดที่มาจากกติกาจะไม่ขึ้น (ตั้งใจ เพื่อไม่ให้ไอเท็มจริงถูกเขียนทับ)
2. ลอง 2 ชิ้นที่ชื่อและค่าต่างกัน ต้องเห็นการ์ดหน้าตาเดียวกันแต่ตัวเลขต่างกัน
3. ดูทั้ง Java และ Bedrock

| อาการ | สาเหตุที่พบบ่อย |
|---|---|
| ไม่ขึ้นการ์ดเลย | `card` ไม่ตรงกับ ID ของ tooltip หรือยังไม่ได้ `/kcore reload` หรืออยู่โหมด Creative |
| ขึ้นการ์ดผิดใบ | มีกติกากว้างกว่าอยู่ข้างบน |
| ทุกชิ้นชื่อเหมือนกัน | พิมพ์ชื่อตายตัวใน Title ให้เปลี่ยนเป็น `{name}` |
| ชื่อหายบน Java | ชื่อเป็นภาษาไทยแต่ใช้โปรแกรมหรือ KaizerCore รุ่นเก่า หรือชื่อมีอักษรพิเศษ |
| ขึ้น `0` ทุกช่อง | ไอเท็มไม่ใช่ MMOItems เลยไม่มีค่านั้น |
| ขึ้น `-` | ไม่ได้ลง PlaceholderAPI หรือ expansion ของ `%...%` นั้น |
| Bedrock ขาดช่องท้ายๆ | ค่าสดเกิน 16 ช่อง |

ต้องมี **KaizerCore** และแพ็กที่ export จาก Tooltip Studio ทั้งฝั่ง Java และ Bedrock
