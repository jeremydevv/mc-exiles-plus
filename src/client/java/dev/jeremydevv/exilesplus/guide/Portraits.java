package dev.jeremydevv.exilesplus.guide;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Original 16-pixel field-guide portraits. Symmetric faces use half masks and fish use full profiles,
 * with separate fur, accent and highlight colors. Layout is fixed across UI scales.
 * Build the sheet once, independent of resource packs or any live entities.
 */
final class Portraits {
    static final int TILE = 16, WIDTH = 256, HEIGHT = 128;
    private static final Map<String, Integer> CELLS = new LinkedHashMap<>();
    private static final int[] PIXELS = new int[WIDTH * HEIGHT];

    private Portraits() { }

    static int index(String name) { return CELLS.getOrDefault(name, 0); }
    static int count() { return CELLS.size(); }
    static int argb(int x, int y) { return PIXELS[y * WIDTH + x]; }

    private enum Face {
        TRACK(3, ".....ll.", "..ll.mm.", "..mm.dd.", "..dd..ll", ".....lmm", "....lmmm", "...lmmma", "...dmmma", "....dds."),
        ELK(0, "..a..a..", "..a.wa..", ".wa.at..", ".taaa...", "...ta..l", "mm..ta.l", "dammlmml",
                ".dmmmmmw", "...dmlmm", "...dwemm", "...deemm", "....dmll", "....dmee", ".....dee", "......dd"),
        BEAR(2, "..llm...", ".lmmmlmm", ".maadmmm", ".ddmmlmm", "..lmmmmm", "..mlldmm", "..mewemm",
                "..mdeell", "..dmmlee", "..dmmaee", "...dmaat", "....ddtt"),
        CAT(1, ".l......", ".lm.....", ".llm...d", ".mammlmd", ".maammmd", ".mmmmmmm", "..mlddmm",
                "..dweemm", "..deeeml", ".lldmmle", "..dlmaat", ".dd.daaa", "....ddtt"),
        RAT(2, "..lll...", ".lmmml..", ".maaatll", ".mtaammm", "..ddmmlm", "...lmmmm", "...mwpem",
                "...deeem", "..llmdll", ".dd.dmla", "...l.dmt", "..d...dd"),
        BIRD(1, "......aa", ".....wat", "....lmmm", "...llmmm", "..llmmmm", "..mmlmmm", "..mwwemm",
                "..mpeelg", "..deeggg", "...mmtgg", "....mltt", "....dmlm", ".....ddd"),
        OWL(2, ".a....ll", ".ta..lmm", "..tallmm", "..mltaam", ".lmwwtmm", ".lmepwtd", ".mmweeag",
                "..dmmaeg", "..ddmlla", "...dmdll", "....dmmd", ".....ddd"),
        FISH(3, ".......aa.......", "......aat.......", "a....llllll.....", "aa..lmmmammll...",
                ".aallmmammmwel..", "..atmmmammmemm..", ".atdmmaaatmmmm..", "at..dmttaaaal...",
                "t....ddaatdd....", "........tt......"),
        PUFFER(1, "......a..a......", "....a.laala.....", "...almmmmmlaa...", "..lmmammlmmml...",
                "..lmaammmmmwwl..", "aammmmmmmtmwel..", ".attmamtmmmeem..", "aatmmmtmmmmmmt..",
                "t.dmaaammlmmdd..", "...daallllaat...", "....dttwwttt....", "....t.dddd.t....", "......t..t......"),
        SHARK(1, ".......l", "......lm", ".....lmm", ".....dmm", "....llmm", "...lmmmm", "..lmaamm",
                ".mdeeemm", "dmmdmmll", "dd.mleee", "...dwewe", "....daaa", ".....ddd"),
        BEE(1, "...ee...", ".....e..", "ww..llll", "wpllmamm", ".plmlamm", "..mmmaam", "..mewemm",
                ".pddeemm", "wpdmmatd", ".p.dmatt", "....ddmm", "......dd"),
        BEETLE(1, ".....a..", "...a.a..", "...wat.l", "....taam", "...lmttl", "..dlmmmm", ".dmllmmd",
                "..mmmaad", ".dmmwemd", ".dmmmeed", "..ddmmdm", ".d..dmda", "....dtat", "......t."),
        SPIDER(1, ".......a", ".a..a.wa", ".t..talm", "..t.lmmm", "d.dlmmlm", ".dmmmaaa", "..mweeme",
                ".ddeeaee", "d.dmamma", "..ddmamm", ".d.admmm", ".d..awdd", "....ta..", ".....t.."),
        OOZE(3, "......ll", "....lllm", "...lwmmm", "..lwmmmm", "..mlmmam", ".lmmaamm", ".mmmeemm",
                ".mmmeemm", ".dmammmd", "dmmmtmmm", "ddmddmmd", ".dd..ddd"),
        SPIRIT(0, "......a.", ".....aa.", "....wam.", "..a.taml", "..a.lamm", "..mlammm", ".llmmmaa",
                ".mlmeeee", ".dmewaee", "..detawe", "..mmeeee", "...dmama", "..t.ddmm", "....t.da", "......t."),
        TREE(0, "...a..a.", "..aawaa.", "....tall", ".a..aall", "..taalmm", "..ldmmlm", ".mmlmmlm",
                ".dmmdddm", "..deaaem", "..dettem", "...dmlml", "...dmddl", "..t.dlmm", "....dm.d", ".....d.."),
        LIZARD(1, "....a..a", "....taal", "...llmla", "..llmmma", ".amlmlmm", ".dmmddmm", "...daeem",
                "..dttemm", "...dmllm", "..lmmemm", "..dmmmmm", "...wewea", "...dmmmd", "....dddd"),
        BOAR(2, "...lll..", "..llmmml", "lmllmmmm", "dammmamm", ".dmmddam", "..mweemm", "..deeemm",
                ".wdmllaa", ".wmmmaat", ".pwmaeet", "..pmaaat", "...dmmmd", "....dddd"),
        SKULL(2, ".....lll", "...llllm", "..llmmmm", "..lmmmmm", "..mmmlmm", "..deeedm", "..deaemm",
                "...eeeme", "...dmmme", "....dmmd", "....meme", "....dedd"),
        HELM(1, "......aa", "....llaa", "...llmma", "..llmmmt", "..lmmmmm", "..daaaat", "..ddtttt",
                "..mdeeem", "..mewaem", "..dmeeld", "...deemm", "...mmdmd", "....ddmd", "......dd"),
        MINER(1, ".....lll", "....lllm", "...lmmgg", "..lmmmgw", ".llllmgg", ".ddddddd", "..lmmmmm",
                "..mweemd", "..deeemm", "..dmmlld", "...daamm", "...dtett", "....dttd", ".....ddd"),
        HOOD(0, "......aa", ".....all", "....almm", "...almma", "...lmmtt", "..lmmatd", "..mmatde",
                "..matede", "..matwpe", "..dmette", "...dmeee", "...dmtee", "....dmat", "....ddmt", "......dt"),
        PIRATE(2, "....dddd", "..ddmmml", ".dmmmaaw", "..maaatm", "..tttttd", "..lmmmdm", "..mewedd",
                "..deeemm", "...dmmee", "...dmaaa", "....dmem", "....ddmd", ".....dt."),
        WIZARD(0, ".....aa.", ".....tal", "......al", ".....alm", ".....amm", "....aamm", "..aaaaaa",
                ".ttttttt", "...lmmlm", "...dwaem", "...deeem", "....lmmd", "....dlda", ".....ddl", "......dd"),
        GOBLIN(1, ".....a..", ".....ta.", ".a..llll", ".ta.llmm", "..tammml", "lddmmmmm", ".dmmeedd",
                "..mdwaem", "...deemm", "...dmmdl", "...wmmmt", "....wett", "....damt", ".....ddd"),
        CRYSTAL(1, ".......w", "......wl", ".....wlm", "..a..llm", ".wa..llm", ".lmmlmlm", ".lmmmdlm",
                "..mdmdlm", "a.dmdmlm", "ta.ddmlm", ".tmdmdlm", "..dmddmm", "....ddmd", "......dd");

        final int top;
        final String[] rows;
        Face(int top, String... rows) {
            this.top = top;
            this.rows = rows;
        }
    }

    private static int mix(int a, int b, int amount) {
        int result = 0xff000000;
        for (int shift = 0; shift < 24; shift += 8) {
            int c = (a >> shift & 255) * (100 - amount) + (b >> shift & 255) * amount;
            result |= c / 100 << shift;
        }
        return result;
    }

    private static void register(Face face, int main, int accent, String... names) {
        int light = mix(main, 0xfff5de, 39), dark = mix(main, 0x0f1220, 44), trim = mix(accent, 0x19182c, 40);
        for (String name : names) {
            int index = CELLS.size();
            if (CELLS.put(name, index) != null || index >= WIDTH * HEIGHT / TILE / TILE)
                throw new IllegalStateException("Invalid portrait table");
            int x0 = index % (WIDTH / TILE) * TILE, y0 = index / (WIDTH / TILE) * TILE;
            for (int row = 0; row < face.rows.length; row++) {
                String mask = face.rows[row];
                if (mask.length() != 8 && mask.length() != TILE || row + face.top >= TILE)
                    throw new IllegalStateException(face.name());
                for (int i = 0; i < mask.length(); i++) {
                    int rgb = switch (mask.charAt(i)) {
                        case 'l' -> light;
                        case 'm' -> main;
                        case 'd' -> dark;
                        case 'a' -> accent;
                        case 't' -> trim;
                        case 'g' -> 0xf9b342;
                        case 'w' -> 0xfff9ef;
                        case 'p' -> 0xb8edff;
                        case 'e' -> 0x151627;
                        default -> 0;
                    };
                    if (rgb == 0) continue;
                    int offset = (y0 + face.top + row) * WIDTH + x0;
                    PIXELS[offset + i] = 0xff000000 | rgb;
                    if (mask.length() == 8) PIXELS[offset + TILE - 1 - i] = mix(rgb, 0x1f1e2a, 9);
                }
            }
        }
    }

    static {
        register(Face.TRACK, 0x90989d, 0xffdc87, "");
        register(Face.ELK, 0x7e96be, 0x83f2ff, "Crystal Elk");
        register(Face.ELK, 0xac6647, 0xffda95, "Feral Elk");
        register(Face.BEAR, 0x555765, 0xc8a787, "Black Bear");
        register(Face.BEAR, 0x956342, 0xefbe86, "Grizzly Bear");
        register(Face.BEAR, 0x6e5762, 0xbc8174, "Dire Bear");
        register(Face.CAT, 0xd29957, 0xfee0b5, "Lynx");
        register(Face.CAT, 0x73528b, 0xdcb0ff, "Gloomtail");
        register(Face.RAT, 0x958273, 0xef9b93, "Sewer Rat");
        register(Face.RAT, 0xe6dcd1, 0xf79298, "Albino Rat");
        register(Face.RAT, 0x725678, 0xe8566d, "Vampire Rat");
        register(Face.BIRD, 0xf1dcc4, 0xf35246, "Chicken");
        register(Face.BIRD, 0x5b9974, 0xfdd471, "Duck");
        register(Face.BIRD, 0xaa563e, 0x56beb1, "Pheasant");
        register(Face.BIRD, 0x8ca67b, 0xf3c472, "Mossbill");
        register(Face.OWL, 0xd85b32, 0xffdd58, "Firecrest");
        register(Face.OWL, 0x80574c, 0xf4e5c8, "Vulture");
        register(Face.OWL, 0x5f8356, 0xff9154, "Thornbeak");
        register(Face.FISH, 0xa99875, 0xd5d0a5, "Cod");
        register(Face.FISH, 0xc46455, 0x79bc95, "Salmon");
        register(Face.FISH, 0xf68431, 0xfff2ce, "Tropical Fish");
        register(Face.PUFFER, 0xf3cc56, 0xab7e44, "Pufferfish");
        register(Face.SHARK, 0xcd9864, 0xffb376, "Sand Shark");
        register(Face.SHARK, 0x597793, 0x8df6ee, "Leech Ray");
        register(Face.SHARK, 0x697a9a, 0xb48bff, "Thrasher");
        register(Face.BEE, 0xffc343, 0x6c452b, "Bee");
        register(Face.BEE, 0xfb8e32, 0x6f4334, "Giant Bee");
        register(Face.BEETLE, 0x8459c3, 0xeaa8ff, "Giant Amethyst Beetle");
        register(Face.BEETLE, 0x54b5b9, 0xe8fc7b, "Glimmerbug");
        register(Face.BEETLE, 0xce5a4f, 0xffb887, "Dragon Shrimp");
        register(Face.SPIDER, 0x8661ad, 0x93eeff, "Gemstone Scorpion");
        register(Face.SPIDER, 0x884248, 0xff6926, "Lava Crawler");
        register(Face.SPIDER, 0xac3633, 0xffc544, "Lava Broodmother");
        register(Face.OOZE, 0x78c952, 0x9fee84, "Slime");
        register(Face.OOZE, 0x838448, 0xadd163, "Sludge");
        register(Face.OOZE, 0x637138, 0xdafb57, "Giant Sludge");
        register(Face.OOZE, 0x9460d3, 0xddbbff, "Mystic Slime");
        register(Face.OOZE, 0xc4452a, 0xffc335, "Lava Slime");
        register(Face.SPIRIT, 0x9ac9d8, 0xd5fbff, "Air Elemental");
        register(Face.SPIRIT, 0xf45c36, 0xffcd58, "Fire Elemental");
        register(Face.SPIRIT, 0x327cbe, 0x74eeff, "Water Elemental");
        register(Face.SPIRIT, 0x9e8ac3, 0xd3ccff, "Vex");
        register(Face.SPIRIT, 0x49a775, 0xbbf978, "Verdant Animalation");
        register(Face.SPIRIT, 0xf1bc4e, 0xfff5b0, "Radiant Animalation");
        register(Face.SPIRIT, 0x44bba8, 0x91ffe1, "Glowing Animalation");
        register(Face.TREE, 0x866249, 0x8fc75c, "Ent");
        register(Face.TREE, 0x624338, 0xdbe862, "Giant Ent");
        register(Face.TREE, 0x9da1a3, 0xf28a3e, "Creaking");
        register(Face.TREE, 0x636845, 0xd1b744, "Swamp Beast");
        register(Face.LIZARD, 0x668752, 0xb4cf6a, "Crocodile");
        register(Face.LIZARD, 0x418778, 0xeac457, "The Basilisk");
        register(Face.LIZARD, 0xb9985e, 0xe3c285, "Sand Wyrm");
        register(Face.LIZARD, 0x77343d, 0xff7a30, "Magmasaur");
        register(Face.BOAR, 0x9e644e, 0xe4a88c, "Hoglin");
        register(Face.BOAR, 0x697275, 0xb55040, "Ravager");
        register(Face.BOAR, 0x7c838c, 0xe6b650, "Crasher");
        register(Face.SKULL, 0xc9c8b9, 0xe9bc56, "Skeletal Archer");
        register(Face.SKULL, 0xccc9bc, 0xef6543, "Skeletal Warrior");
        register(Face.SKULL, 0x85655f, 0xff6b3e, "Charred Skeleton Warrior");
        register(Face.SKULL, 0x92a377, 0xffd868, "Bogged Archer");
        register(Face.SKULL, 0x7d926b, 0xff8249, "Bogged Warrior");
        register(Face.HELM, 0x8395a3, 0xbfd4df, "Armored Skeletal Warrior");
        register(Face.HELM, 0x8995ab, 0xf6c464, "Armored Skeletal Archer");
        register(Face.HELM, 0x586987, 0x8fceff, "Heavy Armored Skeletal Warrior");
        register(Face.HELM, 0x54607b, 0xffb54a, "Heavy Armored Skeletal Archer");
        register(Face.HELM, 0xb39b78, 0xefddb9, "Mummified Warrior");
        register(Face.HELM, 0xb79e72, 0xdfb653, "Mummified Archer");
        register(Face.HELM, 0xe1c692, 0x87c9c0, "Elder Mummified Archer");
        register(Face.HELM, 0xd6b981, 0xc0785c, "Elder Mummified Warrior");
        register(Face.MINER, 0x60936a, 0x96c197, "Zombie Miner");
        register(Face.MINER, 0x649044, 0xd53d3a, "Crazed Zombie Miner");
        register(Face.MINER, 0x589ba6, 0x91f0de, "Drowned Miner");
        register(Face.MINER, 0xa88d60, 0xc7ae8d, "Husked Miner");
        register(Face.MINER, 0xaf8a68, 0xe9c496, "Lost Miner");
        register(Face.HOOD, 0x7765ab, 0xe691eb, "Skeletal Acolyte");
        register(Face.HOOD, 0x7951af, 0x7ddced, "Skeletal Magus");
        register(Face.HOOD, 0x675291, 0xffa55c, "Skeletal Sorcerer");
        register(Face.HOOD, 0x5151a7, 0xf4d872, "Skeletal Archmage");
        register(Face.HOOD, 0x488fbe, 0x87eaf9, "Aquamancer");
        register(Face.HOOD, 0x64555b, 0xd09c60, "Pillager Archer");
        register(Face.HOOD, 0x783b43, 0xe7b957, "Elite Pillager Archer");
        register(Face.HELM, 0x676979, 0x9eb2b4, "Pillager Vindicator");
        register(Face.PIRATE, 0x78997c, 0xca4946, "Undead Pirate");
        register(Face.PIRATE, 0x848773, 0x6faaba, "Undead Deck Hand");
        register(Face.PIRATE, 0xa49b99, 0xf6c152, "Pirate Captain");
        register(Face.PIRATE, 0x509eac, 0x9cefea, "Ghost Pirate");
        register(Face.PIRATE, 0x6d9ab4, 0xc9faff, "Ghost Canoneer");
        register(Face.WIZARD, 0x80ab77, 0x8b519f, "Witch");
        register(Face.WIZARD, 0x9c9fa5, 0x725989, "Evoker");
        register(Face.WIZARD, 0x82a5ae, 0x485f9a, "Illusioner");
        register(Face.GOBLIN, 0xb36941, 0xeec790, "Kobold Grunt");
        register(Face.GOBLIN, 0xb87953, 0xfabe32, "Kobold Hoarder");
        register(Face.GOBLIN, 0x9e5841, 0xe36862, "Kobold Looter");
        register(Face.CRYSTAL, 0x548acb, 0x83e5ff, "Blue Shimmer Crystal");
        register(Face.CRYSTAL, 0xdc453f, 0xff968d, "Red Shimmer Crystal");
        register(Face.CRYSTAL, 0xe8ba3e, 0xffee77, "Yellow Shimmer Crystal");
        register(Face.CRYSTAL, 0x648355, 0xc7de5a, "Mutated Remnants");
        register(Face.CRYSTAL, 0x736089, 0xaf93d6, "Uncharged Enigma Rock");
    }
}
