# 远关与故人的肖像原稿

本轮用内置 imagegen 生成两张原创蚀刻肖像图集。贴图以完整 PNG 入包，界面按行列选取。人物模型、披挂、方块建筑与纹章由项目代码制作。没有调用外部图像生成 API。

## 旅伴

[八人图集](src/main/resources/assets/blockcrown/textures/gui/roadfolk.png) 从左至右、从上至下对应桑禾、老温、苔雁、布岑、赫娅、弥罗、泽娜、乌岱。

```text
Use case: stylized-concept
Asset type: one original 2:1 landscape portrait atlas texture for a medieval campaign RPG. This single rectangular sheet has exactly four equal columns by two equal rows, eight square woodcut busts on warm buff vellum. Heads centered at 12.5%, 37.5%, 62.5%, 87.5% of width and at 25% and 75% height. Clear margins of blank paper around each bust. No printed frames or grid lines, no letters, symbols, or inscriptions anywhere. Even spacing, bald or hat tops complete, chests fade into paper at bottom of each cell.
Style: a hand coloured 16th century European book of trades with delicate etched contours and controlled hatch shadows like an artisan printing from a copper plate. Small bold pools of spot pigment, warm natural skin in ochre wash, richly dark brown ink, dry brushed textures, sparse subtle parchment fibres. Authentic, grounded medieval people drawn from life, individual imperfect faces, charismatic without glamour. Three-quarter views, all angled slightly towards the right since they sit on the left side of a dialogue box. Clear strong silhouettes and unmistakably different faces at thumbnail size.
Read order upper row from left: (1) young adult rosy-cheeked woman army seamstress, auburn hair under a loose cream linen kerchief, red russet wool shoulders, slight worried smile. (2) weathered older river ferryman, bushy silver beard and thick brows, short blue cap and blue boat coat with twisted rope at neck. (3) freckled adult woman forest tracker, ginger side-braid from a dark pine green pointed hood, watchful eyes. (4) powerfully built soot-smudged dark brown-skinned male smith with shaved head, tight black beard, burgundy shirt and a thick brown leather apron.
Lower row: (5) northern woman storekeeper in her fifties, sturdy pale angular face, silver hair, dark fur hat and ice blue winter collar. (6) wiry tanned young male port interpreter with swept back black curls, little dark moustache, turquoise merchant's short cape, one earring. (7) warm umber-skinned desert woman astronomer in her forties, indigo headwrap, ochre and saffron robes, small brass clasp. (8) broad-cheeked East Asian male steppe scout in his thirties, narrow moustache, long straight black hair, russet fur-edged riding cap, red lacquered leather lamellar vest. 
Strict constraints: one wide 4 x 2 uniform atlas ONLY, exactly eight portraits in correct cells. No 3D, CGI, photographic detail, digital fantasy armor, magic, neon, scenery, weapons, hands, watermarks or typography.
```

## 领主

[十六人图集](src/main/resources/assets/blockcrown/textures/gui/peers.png) 按 Dominion.LORDS 的家族顺序排列。即使改投国王，其五官与家族识别仍然保留。

```text
Use case: stylized-concept
Asset type: one square 4 by 4 texture atlas of aristocratic head and shoulder portrait miniatures for a medieval historical strategy RPG. Exactly 16 different original fiction characters, one centered bust per square, four columns of equal width, four rows of equal height. The 16 heads are centered at 12.5%,37.5%,62.5%,87.5% horizontally and vertically. NO gridlines, no text, number, label, caption, border or crest. Consistent blank buff vellum backdrop, delicate paper grain, a little clear paper all around each individual silhouette, every whole head visible. Heads fill their squares, shoulders taper into empty paper at the bottom of each square.
Style: authentic tactile 16th century hand-tinted copperplate book of portraits. Artfully sculpted silhouettes, strong dark brown ink contour, controlled fine cross-hatch in the shadows, ochre watercolour skin, a few rich flat spot pigments on each garment, brushed brass, real patterned chainmail and fur. Decisive marks meant to print small. Weathered faces drawn from life, unabashed local features, varying ages, slightly asymmetrical, grizzled. Sober rather than glamorous. Three quarter views mostly facing to our right. Minimal background. The palette progresses by pairs. 
Subjects from left to right exactly:
Row 1: weathered older man steel-grey hair and beard scar over brow, iron mail and crimson mantle | young adult woman with copper braid and slim brass circlet over crimson cloak | swarthy male sea admiral in late middle age with black eyepatch, black beard, navy scarf | very dark-skinned young man with short curls, blue mail collar. 
Row 2: adult blonde woman ruler with thin gold crown fashioned as antlers and pine green cloak | tough scarred male warrior with long dark brown beard and mossy green fur-lined cloak | tanned man in his early forties brown beard, purple band around brow with single silver lozenge, aubergine mantle | very old bald man with snow-white beard and plum tunic, golden lion brooch.
Row 3: proud middle aged woman, pale blonde locks, ice blue cloak with heavy white fur trim and a little silver coronet | gaunt older man, narrow brown beard, tall dark steel spiked nasal helm and glacial blue mantle | tanned middle aged woman, black updo with a brass pin and small pearl earrings, rich turquoise high collar | round elderly olive man, white moustache, turquoise rolled merchant cap and brown linen collar.
Row 4: dark-skinned adult man with a full black beard and ochre wrapped turban over brass scale mail | regal adult dark-skinned woman, loosely draped orange veil with gold disk at forehead and white gold collar | East Asian male commander with dark goatee and fur brimmed conical helmet, oxblood lamellar armor | East Asian adult woman chief, long dark braids and narrow crimson embroidered headband over black hair, crimson cloak and chain mail.
Strict: EXACTLY FOUR ROWS of FOUR head and shoulder portraits. No extra objects, grouping, hands, weapons, magic, generic faces, digital fantasy glow, CGI or photocollage.
```


## 暮铁与亚麻

[资源包徽记](tools/atelier/mark.png) 用内置 imagegen 生成，作为资源包选择页的小图标。包内直接使用原始 PNG。服饰、面孔、旗布、建筑和所有游戏内像素材质各有自己的绘制程序，见[美术与素材](ART.md)。

```text
Use case: stylized-concept. Asset: square emblem of a historically grounded original medieval game textile and masonry collection called "Twilight Iron & Flax", also printed very small as a resource-pack icon. Make a bold heraldic WOODCUT PRINT, THREE flat inks only. A large, exceptionally legible horse head and short arched neck in strict profile facing left fills almost the entire square. The horse has a simple wrought iron brow piece, a bridle of russet red leather with one small brass buckle, a short flowing mane drawn with a few dramatic carved cuts. A single small ancient three-point golden open circlet floats above the horse's ears, simple and schematic. Sharp, calm steed. Flat full-bleed very dark petroleum blue-green background. Silhouette in pale unbleached flax gold, shadow cuts in the same dark blue-green, a minimal muted cinnabar red accent. Slight imperfections in the very large ink edges. Small areas of parallel, deliberate medieval burin strokes at the neck. Strong sparse design from an old equestrian guild broadside. Empty margin of 8 percent on all edges. Crisp, readable at 64 pixels. No words, no letters, no monograms, no frame, no medallion border, no rider, no printed page mockup, no scenery, no gradient, no CGI, no modern esports or vector logo styling, no glow, no photorealistic finish. Entire image is one square mark, borderless.
```
