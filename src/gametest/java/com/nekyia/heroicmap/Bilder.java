package com.nekyia.heroicmap;

import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import com.sun.net.httpserver.HttpServer;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.NoSuchAlgorithmException;
import java.security.MessageDigest;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.HexFormat;
import javax.imageio.ImageIO;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/**
 * Bilder der Minimap zum Ansehen, nicht zum Vergleichen: baut eine Szene in einer flachen
 * Welt und nimmt die Minimap bei 1, 2 und 4 Pixeln je Block auf, danach das Menü und die
 * Vollbildkarte mit zwei Wegpunkten, zuletzt die selbst gezeichnete Karte der Szene. Mit -Pbilder=&lt;ordner&gt; landen die Bilder dort. Siehe docs/minimap.md, „Bilder“.
 */
public final class Bilder implements FabricClientGameTest {

    private static final String AUSGABE = System.getProperty("heroicmap.bilder", "");

    /** Die Szene um (0, 0); die flache Welt hat Gras auf y = -61. */
    private static final String[] SZENE = {
        "time set noon",
        "weather clear",
        "gamemode spectator @a",
        // Ein Becken, nach Osten tiefer: Wasser von 1 bis 6 Blöcken über Sand.
        "fill -15 -61 -14 -2 -55 -3 stone_bricks",
        "fill -14 -60 -13 -3 -55 -4 air",
        "fill -14 -60 -13 -13 -56 -4 sand",
        "fill -12 -60 -13 -11 -57 -4 sand",
        "fill -10 -60 -13 -9 -58 -4 sand",
        "fill -8 -60 -13 -7 -59 -4 sand",
        "fill -6 -60 -13 -5 -60 -4 sand",
        "fill -14 -60 -13 -3 -55 -4 water replace air",
        // Was aus dem Wasser ragt, liegt vor der Oberfläche: Mangrovenwurzeln und obere Stufen.
        "fill -14 -55 -13 -13 -55 -10 mangrove_roots[waterlogged=true]",
        "fill -14 -55 -7 -13 -55 -4 smooth_stone_slab[type=top,waterlogged=true]",
        // Ein Haus mit Dach aus Platten und Treppen.
        "fill 3 -60 -13 9 -57 -7 oak_planks hollow",
        "fill 3 -56 -13 9 -56 -7 spruce_slab",
        "fill 3 -56 -13 9 -56 -13 spruce_stairs[facing=south]",
        "fill 3 -56 -7 9 -56 -7 spruce_stairs[facing=north]",
        "setblock 6 -55 -10 lantern",
        // Bäume.
        "place feature minecraft:oak 10 -60 6",
        "place feature minecraft:birch 5 -60 11",
        "place feature minecraft:spruce -9 -60 9",
        // Ein Weg und Kleinkram.
        "fill -16 -61 0 15 -61 1 dirt_path",
        "fill -4 -60 4 -1 -60 7 short_grass",
        "fill 0 -60 4 2 -60 6 poppy",
        "setblock -2 -60 -1 chest",
        "setblock 0 -60 -1 glass",
        "setblock 1 -60 -1 light_blue_stained_glass",
        "fill 12 -61 -4 14 -61 -2 ice",
        "fill 12 -60 -14 15 -60 -10 snow[layers=3]",
        "fill 12 -62 8 14 -62 10 stone_bricks",
        "fill 13 -61 9 13 -61 9 lava",
        "fill -14 -61 12 -10 -61 15 farmland",
        "fill -14 -60 12 -10 -60 15 wheat[age=7]",
        "fill 3 -60 2 6 -60 2 white_carpet",
        // Versatz und Form: Bambus, ein Kopf und ein Schild an der Wand des Hauses.
        "fill 8 -60 2 11 -59 3 bamboo",
        "setblock 8 -60 -1 player_head",
        "setblock 6 -58 -6 oak_wall_sign[facing=south]",
    };

    @Override
    public void runTest(ClientGameTestContext context) {
        try (TestSingleplayerContext spiel = context.worldBuilder().create(); var _ = Abschluss.langsamerTakt(context, spiel)) {
            TestServerContext server = spiel.getServer();
            for (String befehl : SZENE) {
                server.runCommand(befehl);
            }
            server.runCommand("tp @a 0.5 -30 0.5 0 90");
            spiel.getConnection().waitForChunksRender();
            leereWelt(context);
            // Die Bilder zeigen die Minimap genordet und ohne Rahmen; gedreht nur in drehen(), Rahmen nur in rahmen().
            context.runOnClient(mc -> {
                Minimap.INSTANZ.setzeDrehen(false);
                Minimap.INSTANZ.setzeSkin(Skin.OHNE);
            });
            for (int scale : new int[] {1, 2, 4}) {
                context.runOnClient(mc -> {
                    Minimap.INSTANZ.setzeScale(scale);
                    Minimap.INSTANZ.setzeZoom(scale);
                });
                context.waitFor(mc -> Minimap.INSTANZ.fertig(), 1200);
                context.waitTicks(2);
                Path bild = context.takeScreenshot(TestScreenshotOptions.of("minimap-" + scale + "px").disableCounterPrefix());
                if (!AUSGABE.isEmpty()) {
                    schneide(context, bild, Path.of(AUSGABE, "minimap-" + scale + "px.png"));
                }
            }
            // Zoom 0,5 bei GUI-Massstab 2: ein Pixel je Block, die Minimap zeichnet mit 1 px fertig. Danach wieder wie zuletzt.
            // Siehe docs/minimap.md, „Bedienung“.
            context.runOnClient(mc -> Minimap.INSTANZ.setzeZoom(0.5));
            context.waitFor(mc -> Minimap.INSTANZ.fertig(), 1200);
            context.waitTicks(2);
            Path halb = context.takeScreenshot(TestScreenshotOptions.of("minimap-zoom-halb").disableCounterPrefix());
            Minimap.Rahmen r = context.computeOnClient(mc -> Minimap.INSTANZ.zuletzt());
            int gs = context.computeOnClient(mc -> mc.getWindow().getGuiScale());
            if (context.computeOnClient(mc -> Minimap.INSTANZ.scale()) != 1 || r == null || gezeichnet(halb, r, gs) < 0.9) {
                throw new AssertionError("Zoom 0,5: Die Minimap zeichnet nicht mit 1 px je Block oder lässt die Mitte leer, siehe " + halb);
            }
            context.runOnClient(mc -> Minimap.INSTANZ.setzeZoom(4));
            context.waitFor(mc -> Minimap.INSTANZ.fertig(), 1200);
            menue(context);
            rahmen(context);
            umriss(context);
            drehen(context, server);
            ausrichtung(context, server);
            fenster(context);
            vollbildkarte(context);
            formen(context, server);
            namenImBogen(context);
            orte(context, server);
            strahl(context, server);
            schleier(context, server);
            selbst(context);
            tueren(context, server);
            pflanzen(context, server);
            pflanzenDesSpielsBleiben(context);
            pflanzenAusPaketen(context, server);
            reliefNah(context, server);
            weitHeraus(context, server);
            koordinatenAmRand(context, server);
        }
    }

    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();
    private static final String[] ECKEN = {"oben links", "oben rechts", "unten links", "unten rechts"};

    /**
     * Die Koordinaten am Rand der Welt mit y, bei GUI-Massstab 1 bis 4, die Minimap klein und gross in jeder Ecke: Die Zeile
     * liegt ganz auf dem Schirm (mod#157). Mit -Pbilder bei GS 4, halb so gross: die kleinste Minimap oben links und oben rechts
     * als Streifen über die ganze Breite, koordinaten-rand.png, und die grösste oben links, koordinaten-gross.png.
     * Siehe docs/minimap.md, „Koordinaten“.
     */
    private static void koordinatenAmRand(ClientGameTestContext context, TestServerContext server) {
        Path sicherung = FabricLoader.getInstance().getGameDir().resolve("heroicmap-koordinaten-test.properties");
        int[] vorher = context.computeOnClient(mc -> new int[] {mc.getWindow().getWidth(), mc.getWindow().getHeight(), mc.options.guiScale().get()});
        context.runOnClient(mc -> {
            Minimap.INSTANZ.schreibe(sicherung);
            Minimap.INSTANZ.setzeKoordinaten(Minimap.Koordinaten.XYZ);
        });
        server.runCommand("tp @a -29999000.5 -60 -29999000.5 0 90");
        context.waitTicks(40);
        context.getInput().resizeWindow(1280, 960);
        List<String> fehler = new ArrayList<>();
        BufferedImage[] ecken = new BufferedImage[2];
        BufferedImage[] gross = new BufferedImage[1];
        try {
            for (int gs = 1; gs <= 4; gs++) {
                int g = gs;
                context.runOnClient(mc -> {
                    mc.options.guiScale().set(g);
                    mc.resizeGui();
                });
                context.waitTicks(2);
                for (int seite : new int[] {Minimap.KLEINSTE, Minimap.GROESSTE}) {
                    for (int ecke = 0; ecke < ECKEN.length; ecke++) {
                        int e = ecke;
                        context.runOnClient(mc -> {
                            int b = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
                            Minimap.INSTANZ.stelle(e % 2 == 0 ? 0 : b, e < 2 ? 0 : h, seite, b, h);
                        });
                        context.waitTicks(2);
                        String f = context.computeOnClient(mc -> {
                            int b = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
                            int[] k = Minimap.INSTANZ.koordinatenKasten();
                            Minimap.Rahmen r = Minimap.INSTANZ.zuletzt();
                            String lage = "Schirm " + b + " × " + h + ", Minimap " + r.x() + ", " + r.y() + " Seite " + r.seite();
                            if (k == null) {
                                return "keine Zeile; " + lage;
                            }
                            LOGGER.info("Koordinaten GS {}, Seite {}, {}: x {} bis {}, y {} bis {}; {}", g, seite, ECKEN[e], k[0], k[0] + k[2], k[1], k[1] + k[3], lage);
                            return k[0] >= 0 && k[1] >= 0 && k[0] + k[2] <= b && k[1] + k[3] <= h ? null
                                    : "x " + k[0] + " bis " + (k[0] + k[2]) + ", y " + k[1] + " bis " + (k[1] + k[3]) + "; " + lage;
                        });
                        if (f != null) {
                            fehler.add("GS " + g + ", Seite " + seite + ", " + ECKEN[e] + ": " + f);
                        }
                        if (g == 4 && (seite == Minimap.KLEINSTE ? e < 2 : e == 0)) {
                            Path bild = context.takeScreenshot(TestScreenshotOptions.of("koordinaten-" + seite + "-" + e).disableCounterPrefix());
                            try {
                                BufferedImage ganz = ImageIO.read(bild.toFile());
                                int w = ganz.getWidth() / 2, hh = ganz.getHeight() / 2;
                                BufferedImage halb = new BufferedImage(w, hh, BufferedImage.TYPE_INT_RGB);
                                halb.getGraphics().drawImage(ganz, 0, 0, w, hh, null);
                                // Über die ganze Breite, so schneidet nur der Schirm die Zeile; 96 Einheiten hoch reicht unter die Zeile.
                                if (seite == Minimap.KLEINSTE) {
                                    ecken[e] = halb.getSubimage(0, 0, w, hh * 2 / 5);
                                } else {
                                    gross[0] = halb;
                                }
                            } catch (IOException ex) {
                                throw new UncheckedIOException(ex);
                            }
                        }
                    }
                }
            }
            if (!AUSGABE.isEmpty()) {
                BufferedImage alle = new BufferedImage(ecken[0].getWidth(), 2 * ecken[0].getHeight(), BufferedImage.TYPE_INT_RGB);
                alle.getGraphics().drawImage(ecken[0], 0, 0, null);
                alle.getGraphics().drawImage(ecken[1], 0, ecken[0].getHeight(), null);
                ImageIO.write(alle, "png", Path.of(AUSGABE, "koordinaten-rand.png").toFile());
                ImageIO.write(gross[0], "png", Path.of(AUSGABE, "koordinaten-gross.png").toFile());
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            context.getInput().resizeWindow(vorher[0], vorher[1]);
            context.runOnClient(mc -> {
                mc.options.guiScale().set(vorher[2]);
                mc.resizeGui();
                Minimap.INSTANZ.lies(sicherung);
            });
            server.runCommand("tp @a 0.5 -30 0.5 0 90");
            try {
                Files.deleteIfExists(sicherung);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        if (!fehler.isEmpty()) {
            throw new AssertionError("Koordinaten nicht ganz auf dem Schirm, " + fehler.size() + " Fälle: " + String.join(" | ", fehler));
        }
    }

    /** Eine Ebene mit Flächen, Kreis, Linie und Kartenschrift um den Spieler; der Teil wie vom Plugin. */
    private static final String FORMEN = """
            {"v":1,"typ":"ebene","id":"test:formen","version":"1","teil":1,"teile":1,"objects":[
              {"type":"region","fill":"#3060E080","polygons":[{"outer":[[-12,-12],[4,-12],[4,-4],[-4,-4],[-4,4],[-12,4]],
                "holes":[[[-10,-10],[-6,-10],[-6,-6],[-10,-6]]]}]},
              {"type":"region","fill":"#E0403080","stroke":{"color":"#FFFFFF","width":1,"style":"dashed"},
                "polygons":[{"outer":[[2,2],[14,2],[2,14]]}]},
              {"type":"circle","id":"see","center":[9,-8],"radius":5,"fill":"#40C04060","stroke":{"style":"dashed"}},
              {"type":"line","points":[[-15,10],[0,8],[15,14]],"stroke":{"color":"#FFD700","width":3,"style":"dashed","dash":[6,4]}},
              {"type":"label","text":"Westmeer","path":[[-14,13],[0,9],[14,12]],"size":3,"spacing":0.2,"color":"#2B3A55",
                "outline":{"color":"#F2E8D0CC","width":1}}
            ]}""";

    /** Die Wegpunkte der eigenen Region in der Szene der Formen, rechts vom Spieler zwischen Kreis und Dreieck der Ebene. */
    private static final int[][] DREIECK = {{6, -2}, {12, -3}, {8, 1}};

    /**
     * Nadeln in drei Grössen, ein Banner mit Bild, eins mit Entwurf und Krone ohne Bild, und eine Kartenschrift; Bilder
     * und Sprites holt der Mod von einem Server im Test.
     */
    private static final String ORTE = """
            {"v":1,"typ":"ebene","id":"test:orte","version":"1","teil":1,"teile":1,"objects":[
              {"type":"pin","id":"nordhafen","at":[0.5,0.5],"size":"large","name":"Nordhafen","color":"#3A6EA5",
                "symbol":{"large":"images/anker.png","medium":"images/anker-m.png"}},
              {"type":"pin","at":[-9,-7],"name":"Eichenfeld","symbol":{"medium":"images/anker-m.png"}},
              {"type":"pin","at":[9,9],"size":"small","name":"Furt"},
              {"type":"banner","id":"westmark","at":[10,-9],"name":"Westmark","image":"images/banner.png"},
              {"type":"banner","id":"suedburg","at":[-20,12],"name":"Südburg","design":"suedreich","capital":true},
              {"type":"label","text":"Nordland","path":[[-14,-12],[14,-14]],"size":3,"outline":{"width":1}}
            ]}""";

    /**
     * Nadeln und Banner mit ihren Namen in der Kartenschrift unter dem Fuss, in fester Grösse: die Minimap
     * bei 4 px und Zoom 2 ohne Angeheftetes, mit angehefteter Nadel und angeheftetem Banner, und nah am
     * Banner; dann die Vollbildkarte, dort einmal mit „Unicode-Schrift erzwingen“; zuletzt die Grössen
     * des Banners nebeneinander.
     * Siehe docs/ebenen.md, „Nadeln“,
     * und docs/ebenen.md, „Banner“.
     */
    private static void orte(ClientGameTestContext context, TestServerContext server) {
        HttpServer bilder = bilderServer(Map.of("anker.png", bild(16, 16, ANKER), "anker-m.png", bild(9, 9, ANKER), "banner.png",
                bild(21, 40, BANNER), "koepfe/" + KOPF + ".png", KOPF_PNG), Map.of("orte/oben/satz.json", SATZ.getBytes(StandardCharsets.UTF_8),
                "orte/oben/suedreich.png", bild(SPRITE_BREITE, SPRITE_HOEHE, OHNE_KRONE),
                "orte/oben/krone/suedreich.png", bild(SPRITE_BREITE, SPRITE_HOEHE, MIT_KRONE)));
        // Der Server im Test hört den Kanal nicht: Der Test lässt die Frage nach dem geheimen Banner als gesendet gelten.
        List<Geheimbanner.Schluessel> geheimGefragt = new ArrayList<>();
        Geheimbanner.fragen = geheimGefragt::add;
        try {
            context.runOnClient(mc -> {
                Ebenen.INSTANZ.empfange(JsonParser.parseString("""
                        {"v":1,"typ":"ebenen","jetzt":1,"ebenen":[{"id":"test:orte","name":{"de":"Orte","en":"Places"},
                          "visible":true,"order":1,"version":"1"},{"id":"test:geheim","name":{"de":"Geheim","en":"Secret"},
                          "visible":true,"order":2,"version":"1","secret":true},{"id":"test:koepfe","name":{"de":"Köpfe","en":"Heads"},
                          "visible":true,"order":3,"version":"1"}]}""").getAsJsonObject());
                Symbole.INSTANZ.basis(JsonParser.parseString("{\"url\":\"http://127.0.0.1:" + bilder.getAddress().getPort() + "/tiles\"}")
                        .getAsJsonObject(), InetAddress.getLoopbackAddress());
                Ebenen.Teil t = Ebenen.Teil.lies(ORTE);
                if (t == null || t.nadeln().size() != 5) {
                    throw new AssertionError("Teil der Orte nicht lesbar");
                }
                Ebenen.INSTANZ.teil(t);
                Ebenen.INSTANZ.teil(Ebenen.Teil.lies(GEHEIM));
                Ebenen.INSTANZ.teil(Ebenen.Teil.lies(KOEPFE));
                // Ein altes Rechteck links unten, wie es bis 0.2.15 das Menü setzte (docs/wegpunkte.md, „Regionen“).
                Wegpunkte.INSTANZ.setze(Ebenen.UEBERWELT, -14, 2, -5, 8);
                Minimap.INSTANZ.setzeScale(4);
                Minimap.INSTANZ.setzeZoom(2);
            });
            context.waitFor(mc -> Symbole.INSTANZ.banner("test:orte", "1", "images/banner.png") != null
                    && Symbole.INSTANZ.symbol("test:orte", "1", "images/anker.png", 16) != null && Minimap.INSTANZ.fertig(), 600);
            // Ohne Angeheftetes, dann mit, beide 24,7 Blöcke vom Banner bei (10, -9), so steht es noch ganz auf der Minimap;
            // zuletzt nah an ihm. Siehe docs/ebenen.md, „Banner“.
            BufferedImage[] teile = new BufferedImage[3];
            teile[0] = minimapBei(context, server, -7.5, 8.5, "orte-ohne");
            context.runOnClient(mc -> {
                Wegpunkte.INSTANZ.umschaltenNadel("test:orte", "nordhafen");
                Wegpunkte.INSTANZ.umschaltenNadel("test:orte", "westmark");
            });
            teile[1] = minimapBei(context, server, -7.5, 8.5, "orte-angeheftet");
            teile[2] = minimapBei(context, server, 7.5, -6.5, "orte-nah");
            BufferedImage minimap = nebeneinander(0, teile);
            server.runCommand("tp @a 0.5 -30 0.5 0 90");
            context.waitFor(mc -> mc.player != null && Math.abs(mc.player.getX() - 0.5) < 0.1 && Minimap.INSTANZ.fertig(), 600);
            Path baum = testsatz();
            context.runOnClient(mc -> mc.gui.setScreen(new Karte(Satz.lies(baum))));
            context.waitTicks(20);
            // Das geheime Banner fragte beim Zeichnen; die Antwort des Plugins legt der Test selbst ab.
            if (!context.computeOnClient(mc -> geheimGefragt.contains(new Geheimbanner.Schluessel("test:geheim", "1", "geheimreich", false)))) {
                throw new AssertionError("Das geheime Banner fragte nicht über den Kanal: " + geheimGefragt);
            }
            context.runOnClient(mc -> Geheimbanner.INSTANZ.antwort(Geheimbanner.Antwort.lies(geheimeAntwort())));
            context.waitTicks(20);
            Path karte = context.takeScreenshot(TestScreenshotOptions.of("orte-karte").disableCounterPrefix());
            nameImBogen(context, karte);
            spriteUmDenFuss(context, karte);
            geheimUmDenFuss(context, karte);
            gleichGrossAufZweiStufen(context, karte);
            // Die Option tauscht die Schriften ohne Neuladen; die gespeicherte Kartenschrift baut neu.
            int vorher = context.computeOnClient(mc -> Formen.generation);
            context.runOnClient(mc -> mc.options.forceUnicodeFont().set(true));
            context.waitTicks(10);
            if (context.computeOnClient(mc -> Formen.generation) <= vorher) {
                throw new AssertionError("„Unicode-Schrift erzwingen“ hob die Generation der Kartenschrift nicht");
            }
            Path unicode = context.takeScreenshot(TestScreenshotOptions.of("orte-unicode").disableCounterPrefix());
            context.runOnClient(mc -> mc.options.forceUnicodeFont().set(false));
            context.waitTicks(10);
            tafel(context);
            BufferedImage groessen = groessen(context);
            koepfe(context, server);
            if (!AUSGABE.isEmpty()) {
                try {
                    ImageIO.write(minimap, "png", Path.of(AUSGABE, "orte.png").toFile());
                    ImageIO.write(groessen, "png", Path.of(AUSGABE, "banner-groessen.png").toFile());
                    Files.copy(karte, Path.of(AUSGABE, "orte-karte.png"), StandardCopyOption.REPLACE_EXISTING);
                    Files.copy(unicode, Path.of(AUSGABE, "orte-unicode.png"), StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }
            context.runOnClient(mc -> {
                mc.gui.setScreen(null);
                Ebenen.INSTANZ.leeren();
                Symbole.INSTANZ.leeren();
                Wegpunkte.INSTANZ.loesche(Wegpunkte.INSTANZ.region(Ebenen.UEBERWELT, -10, 5));
                Wegpunkte.INSTANZ.umschaltenNadel("test:orte", "nordhafen");
                Wegpunkte.INSTANZ.umschaltenNadel("test:orte", "westmark");
                Minimap.INSTANZ.setzeZoom(4);
            });
        } finally {
            bilder.stop(0);
            Geheimbanner.fragen = Kanal::frageBanner;
            context.runOnClient(mc -> Geheimbanner.INSTANZ.leeren());
        }
    }

    /** Die Minimap mit dem Spieler bei (x, z), sobald sie fertig ist. */
    private static BufferedImage minimapBei(ClientGameTestContext context, TestServerContext server, double x, double z, String name) {
        server.runCommand("tp @a " + x + " -30 " + z + " 0 90");
        context.waitFor(mc -> mc.player != null && Math.abs(mc.player.getX() - x) < 0.1 && Math.abs(mc.player.getZ() - z) < 0.1
                && Minimap.INSTANZ.fertig(), 600);
        context.waitTicks(2);
        return mitRand(context, context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix()));
    }

    /** Die Bilder oben bündig nebeneinander; was ein niedrigeres frei lässt, in der Farbe {@code grund}. */
    private static BufferedImage nebeneinander(int grund, BufferedImage... teile) {
        int breite = 0, hoehe = 0;
        for (BufferedImage t : teile) {
            breite += t.getWidth();
            hoehe = Math.max(hoehe, t.getHeight());
        }
        BufferedImage alle = new BufferedImage(breite, hoehe, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = alle.createGraphics();
        g.setColor(new Color(grund));
        g.fillRect(0, 0, breite, hoehe);
        g.dispose();
        int x = 0;
        for (BufferedImage t : teile) {
            alle.getGraphics().drawImage(t, x, 0, null);
            x += t.getWidth();
        }
        return alle;
    }

    /**
     * Das Banner des Tests wie bis 0.2.12 und höchstens 32 und 24 Einheiten hoch nebeneinander, bei
     * GUI-Massstab 2 im Fenster des Tests und bei 3 in 1280 × 720. Siehe docs/ebenen.md, „Banner“.
     */
    private static BufferedImage groessen(ClientGameTestContext context) {
        int[] vorher = context.computeOnClient(mc -> new int[] {mc.getWindow().getWidth(), mc.getWindow().getHeight(), mc.options.guiScale().get()});
        BufferedImage[] teile = new BufferedImage[2];
        for (int i = 0; i < 2; i++) {
            int gs = i + 2;
            if (gs == 3) {
                context.getInput().resizeWindow(1280, 720);
            }
            context.runOnClient(mc -> {
                mc.options.guiScale().set(gs);
                mc.resizeGui();
                mc.gui.setScreen(new Groessen(Symbole.INSTANZ.banner("test:orte", "1", "images/banner.png")));
            });
            context.waitTicks(5);
            int echt = context.computeOnClient(mc -> mc.getWindow().getGuiScale());
            if (echt != gs) {
                throw new AssertionError("GUI-Massstab " + echt + " statt " + gs);
            }
            Path bild = context.takeScreenshot(TestScreenshotOptions.of("banner-groessen-" + gs).disableCounterPrefix());
            try {
                teile[i] = ImageIO.read(bild.toFile()).getSubimage(0, 0, Groessen.BREITE * gs, Groessen.HOEHE * gs);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        context.getInput().resizeWindow(vorher[0], vorher[1]);
        context.runOnClient(mc -> {
            mc.gui.setScreen(null);
            mc.options.guiScale().set(vorher[2]);
            mc.resizeGui();
        });
        context.waitTicks(2);
        return nebeneinander(Groessen.GRUND, teile);
    }

    /** Ein Schirm nur für das Bild der Grössen: alt, 32, 24, je mit dem Fuss auf derselben Linie. */
    private static final class Groessen extends Screen {

        static final int BREITE = 160, HOEHE = 100, GRUND = 0x6D8F4A;
        private final Symbole.Textur bild;

        Groessen(Symbole.Textur bild) {
            super(Component.literal("Grössen"));
            this.bild = bild;
        }

        @Override
        public void extractBackground(GuiGraphicsExtractor g, int mausX, int mausY, float delta) {
        }

        @Override
        public void extractRenderState(GuiGraphicsExtractor g, int mausX, int mausY, float delta) {
            int gs = minecraft.getWindow().getGuiScale();
            g.fill(0, 0, BREITE, HOEHE, 0xFF000000 | GRUND);
            String[] namen = {"alt", "32", "24"};
            for (int i = 0; i < namen.length; i++) {
                int x = 30 + 50 * i;
                g.centeredText(font, Component.literal(namen[i]), x, 8, 0xFFFFFFFF);
                g.pose().pushMatrix();
                g.pose().translate(x, 90);
                if (i == 0) {
                    // Wie bis 0.2.12: ein Pixel des Bilds je Einheit des GUI.
                    g.blit(RenderPipelines.GUI_TEXTURED, bild.id(), -bild.breite() / 2, -bild.hoehe(), 0, 0, bild.breite(), bild.hoehe(),
                            bild.breite(), bild.hoehe(), bild.breite(), bild.hoehe());
                } else {
                    Ebenen.banner(g, bild, gs, i == 1 ? 32 : 24, 1);
                }
                g.pose().popMatrix();
            }
        }
    }

    /**
     * Am Bildschirmfoto der Vollbildkarte: Der Name von „Westmark“ liegt im Bogen waagrecht mittig unter dem Fuss des
     * Banners, sein tiefster Punkt unter dem Fuss, die Enden höher. Gezählt werden die Pixel in der Schriftfarbe in einem
     * Band von 4 Einheiten über bis 18 unter dem Fuss und 36 zu beiden Seiten; „Nordland“ endet darüber, „Eichenfeld“
     * liegt links daneben. Siehe docs/ebenen.md, „Banner“.
     */
    private static void nameImBogen(ClientGameTestContext context, Path bild) {
        int gs = context.computeOnClient(mc -> mc.getWindow().getGuiScale());
        float[] fuss = context.computeOnClient(mc -> ((Karte) mc.gui.screen()).fuss(Ebenen.INSTANZ.nadeln("test:orte").stream()
                .filter(o -> "westmark".equals(o.id())).findFirst().orElseThrow()));
        BufferedImage b;
        try {
            b = ImageIO.read(bild.toFile());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        int fx = Math.round(fuss[0] * gs), fy = Math.round(fuss[1] * gs), n = 0;
        int links = Integer.MAX_VALUE, rechts = Integer.MIN_VALUE, unten = Integer.MIN_VALUE, linksY = 0, rechtsY = 0;
        for (int y = Math.max(0, fy - 4 * gs); y <= Math.min(b.getHeight() - 1, fy + 18 * gs); y++) {
            for (int x = Math.max(0, fx - 36 * gs); x <= Math.min(b.getWidth() - 1, fx + 36 * gs); x++) {
                int rgb = b.getRGB(x, y);
                if (Math.abs((rgb >> 16 & 0xFF) - 0x2B) <= 10 && Math.abs((rgb >> 8 & 0xFF) - 0x2B) <= 10 && Math.abs((rgb & 0xFF) - 0x2B) <= 10) {
                    n++;
                    if (x < links) {
                        links = x;
                        linksY = y;
                    }
                    if (x > rechts) {
                        rechts = x;
                        rechtsY = y;
                    }
                    unten = Math.max(unten, y);
                }
            }
        }
        if (n < 50) {
            throw new AssertionError("Unter dem Fuss von „Westmark“ kaum Schrift: " + n + " Pixel");
        }
        float mitte = (links + rechts) / 2f / gs - fuss[0], tief = unten / (float) gs - fuss[1];
        boolean gewoelbt = linksY < unten - 3 * gs && rechtsY < unten - 3 * gs;
        if (Math.abs(mitte) > 3 || tief < 5 || tief > 16 || !gewoelbt) {
            throw new AssertionError("Name im Bogen nicht mittig unter dem Fuss: Mitte " + mitte + " Einheiten neben ihm, der tiefste Punkt "
                    + tief + " darunter, die Enden bei y " + linksY / (float) gs + " und " + rechtsY / (float) gs + " gegen " + unten / (float) gs);
        }
    }

    /** Eine geheime Ebene mit einem Banner, dessen Sprite über den Kanal kommt; die Ebene hat keine Bilder auf dem Server. */
    private static final String GEHEIM = """
            {"v":1,"typ":"ebene","id":"test:geheim","version":"1","teil":1,"teile":1,"objects":[
              {"type":"banner","id":"wacht","at":[18,8],"name":"Wacht","design":"geheimreich"}
            ]}""";
    /** Das Sprite von „Wacht“: 16 × 30, der Fuss bei (8, 30) wie unten mittig, in einer eigenen Farbe. */
    private static final int GEHEIM_BREITE = 16, GEHEIM_HOEHE = 30, GEHEIM_FARBE = 0xD9A01F;

    /** Die Antwort des Plugins auf die Frage nach dem Sprite von „Wacht“, wie in seiner Doku. */
    private static String geheimeAntwort() {
        return "{\"v\":1,\"typ\":\"banner\",\"jetzt\":1,\"ebene\":\"test:geheim\",\"version\":\"1\",\"entwurf\":\"geheimreich\","
                + "\"krone\":false,\"satz\":{\"foot\":[8,30],\"angle\":0.0},\"png\":\""
                + java.util.Base64.getEncoder().encodeToString(bild(GEHEIM_BREITE, GEHEIM_HOEHE, GEHEIM_FARBE)) + "\"}";
    }

    /** Am Bildschirmfoto: Das Sprite von „Wacht“ steht um seinen Fuss, wie das von „Südburg“. Siehe docs/ebenen.md, „Geheime Banner“. */
    private static void geheimUmDenFuss(ClientGameTestContext context, Path bild) {
        int gs = context.computeOnClient(mc -> mc.getWindow().getGuiScale()), f = Ebenen.faktor(GEHEIM_BREITE, GEHEIM_HOEHE, gs);
        float[] fuss = context.computeOnClient(mc -> ((Karte) mc.gui.screen()).fuss(Ebenen.INSTANZ.nadeln("test:geheim").getFirst()));
        int[] k = kastenDerFarbe(bild, Math.round(fuss[0] * gs), Math.round(fuss[1] * gs), gs, GEHEIM_FARBE);
        int sollLinks = Math.round(fuss[0] * gs) - 8 * f + f, sollOben = Math.round(fuss[1] * gs) - 30 * f + f;
        if (k == null || Math.abs(k[0] - sollLinks) > 1 || Math.abs(k[1] - sollOben) > 1) {
            throw new AssertionError("Geheimes Banner nicht um seinen Fuss: " + (k == null ? "kein Pixel" : "links oben bei " + k[0] + "," + k[1])
                    + " statt " + sollLinks + "," + sollOben);
        }
    }

    /** Der Kasten {links, oben, rechts, unten} der Pixel genau in {@code farbe} um (fx, fy), oder null ohne solche Pixel. */
    private static int[] kastenDerFarbe(Path bild, int fx, int fy, int gs, int farbe) {
        BufferedImage b;
        try {
            b = ImageIO.read(bild.toFile());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        int[] k = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (int y = Math.max(0, fy - 70 * gs); y <= Math.min(b.getHeight() - 1, fy + 40 * gs); y++) {
            for (int x = Math.max(0, fx - 40 * gs); x <= Math.min(b.getWidth() - 1, fx + 40 * gs); x++) {
                if ((b.getRGB(x, y) & 0xFFFFFF) == farbe) {
                    k[0] = Math.min(k[0], x);
                    k[1] = Math.min(k[1], y);
                    k[2] = Math.max(k[2], x);
                    k[3] = Math.max(k[3], y);
                }
            }
        }
        return k[0] == Integer.MAX_VALUE ? null : k;
    }

    /** Das Sprite von „Südburg“, 20 × 46 wie der Satz oben, mit dem Fuss nicht unten mittig; ohne Krone eine andere Farbe. */
    private static final int SPRITE_BREITE = 20, SPRITE_HOEHE = 46, FUSS_X = 6, FUSS_Y = 40, OHNE_KRONE = 0xC03AC0, MIT_KRONE = 0x1FA88C;
    private static final String SATZ = "{\"foot\":[" + FUSS_X + "," + FUSS_Y + "],\"angle\":0}";

    /**
     * Am Bildschirmfoto der Vollbildkarte: Das Sprite von „Südburg“ steht mit Krone, und seine linke obere Ecke liegt
     * {@code foot} aus {@code satz.json} links über dem Ort, mal so viele Pixel des Schirms je Pixel, wie der Mod nimmt.
     * Gesucht werden die Pixel in der Farbe des Sprites mit Krone um den Fuss. Siehe docs/ebenen.md, „Banner“.
     */
    private static void spriteUmDenFuss(ClientGameTestContext context, Path bild) {
        int gs = context.computeOnClient(mc -> mc.getWindow().getGuiScale()), f = Ebenen.faktor(SPRITE_BREITE, SPRITE_HOEHE, gs);
        float[] fuss = context.computeOnClient(mc -> ((Karte) mc.gui.screen()).fuss(Ebenen.INSTANZ.nadeln("test:orte").stream()
                .filter(o -> "suedburg".equals(o.id())).findFirst().orElseThrow()));
        BufferedImage b;
        try {
            b = ImageIO.read(bild.toFile());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        int fx = Math.round(fuss[0] * gs), fy = Math.round(fuss[1] * gs), ohne = 0;
        int links = Integer.MAX_VALUE, oben = Integer.MAX_VALUE, rechts = Integer.MIN_VALUE, unten = Integer.MIN_VALUE;
        for (int y = Math.max(0, fy - 70 * gs); y <= Math.min(b.getHeight() - 1, fy + 40 * gs); y++) {
            for (int x = Math.max(0, fx - 40 * gs); x <= Math.min(b.getWidth() - 1, fx + 40 * gs); x++) {
                int rgb = b.getRGB(x, y) & 0xFFFFFF;
                if (rgb == MIT_KRONE) {
                    links = Math.min(links, x);
                    oben = Math.min(oben, y);
                    rechts = Math.max(rechts, x);
                    unten = Math.max(unten, y);
                } else if (rgb == OHNE_KRONE) {
                    ohne++;
                }
            }
        }
        if (ohne > 0 || links == Integer.MAX_VALUE) {
            throw new AssertionError("„Südburg“ steht nicht mit dem Sprite mit Krone: " + ohne + " Pixel ohne Krone, mit Krone "
                    + (links == Integer.MAX_VALUE ? "keins" : "da"));
        }
        // Der gelbe Rand des Bilds deckt die äusserste Reihe; die Fläche beginnt einen Pixel des Sprites weiter innen.
        int sollLinks = fx - FUSS_X * f + f, sollOben = fy - FUSS_Y * f + f;
        if (Math.abs(links - sollLinks) > 1 || Math.abs(oben - sollOben) > 1) {
            throw new AssertionError("Sprite nicht um seinen Fuss: links oben bei " + links + "," + oben + " statt " + sollLinks + "," + sollOben
                    + " (Fuss " + fx + "," + fy + ", " + f + " Pixel je Pixel)");
        }
    }

    /** Die Antwort des Plugins auf die Frage nach der Tafel von „Nordhafen“. */
    private static final String TAFEL = """
            {"v":1,"typ":"tafel","ebene":"test:orte","version":"1","id":"nordhafen","panel":{"blocks":[
              {"type":"title","text":"Nordhafen"},
              {"type":"lines","lines":["Hafen am Nordufer","Gegründet im Frühling"]},
              {"type":"rating","rows":[{"label":"Handel","value":4,"max":5},{"label":"Wehr","value":2,"max":5}]}
            ]}}""";

    /**
     * Auf der offenen Vollbildkarte: die Tafel von „Nordhafen“ beim Zeigen, dann per Klick gehalten, während
     * der Zeiger woanders steht; Escape schliesst erst die Tafel, die Karte bleibt. Mit dem Zeiger auf der
     * Nadel schliesst der zweite Escape die Karte. Der Server im Test hört den Kanal nicht: Der Test lässt
     * die Frage als gesendet gelten und legt die Antwort des Plugins selbst ab. Siehe docs/ebenen.md, „Infotafel“.
     */
    private static void tafel(ClientGameTestContext context) {
        Tafeln.fragen = z -> true;
        try {
            tafelSchritte(context);
        } finally {
            Tafeln.fragen = Kanal::frageTafel;
        }
    }

    private static void tafelSchritte(ClientGameTestContext context) {
        int k = context.computeOnClient(mc -> mc.getWindow().getGuiScale());
        int breite = context.computeOnClient(mc -> mc.getWindow().getGuiScaledWidth());
        int hoehe = context.computeOnClient(mc -> mc.getWindow().getGuiScaledHeight());
        // Der Fuss der grossen Nadel liegt beim Spieler in der Mitte; der Zeiger aufs Schild, über dem eigenen Kopf.
        context.getInput().setCursorPos(breite / 2.0 * k, (hoehe / 2.0 - 24) * k);
        context.waitTicks(6);
        context.runOnClient(mc -> Tafeln.INSTANZ.antwort(Tafeln.Antwort.lies(TAFEL)));
        context.waitTicks(10);
        Path zeigen = context.takeScreenshot(TestScreenshotOptions.of("tafel-zeigen").disableCounterPrefix());
        tafelMassstab(context);
        context.getInput().setCursorPos(breite / 2.0 * k, (hoehe / 2.0 - 24) * k);
        context.waitTicks(10);
        // Ein Klick hält die Tafel nicht (mod#75): Geht der Zeiger weg, ist sie nach dem Nachlauf zu.
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.getInput().setCursorPos(10 * k, (hoehe - 10) * k);
        context.waitTicks(20);
        if (context.computeOnClient(mc -> ((Karte) mc.gui.screen()).tafelOffen())) {
            throw new AssertionError("Ein Klick hielt die Tafel offen");
        }
        // Zurück auf die Nadel: Die Tafel geht wieder auf, und Escape schliesst gleich die Karte.
        context.getInput().setCursorPos(breite / 2.0 * k, (hoehe / 2.0 - 24) * k);
        context.waitTicks(10);
        context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        context.waitTicks(5);
        if (context.computeOnClient(mc -> mc.gui.screen() instanceof Karte)) {
            throw new AssertionError("Escape auf der Nadel schloss die Karte nicht");
        }
        if (!AUSGABE.isEmpty()) {
            try {
                Files.copy(zeigen, Path.of(AUSGABE, "tafel-zeigen.png"), StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }

    /** Die innere Linie des Rahmens der Tafel im Skin „ohne“, 1 Einheit der Tafel breit. */
    private static final int TAFEL_LINIE = 0x3A3A44;

    /**
     * Die Tafel von „Nordhafen“ bei 1920 × 1080: bei GUI-Massstab 2 wie bisher, bei 4, dem Wert von Auto dort, gleich
     * gross in Pixeln wie bei 2. Gemessen an der inneren Linie ihres Rahmens im Bildschirmfoto. Siehe docs/ebenen.md, „Infotafel“.
     */
    private static void tafelMassstab(ClientGameTestContext context) {
        int[] vorher = context.computeOnClient(mc -> new int[] {mc.getWindow().getWidth(), mc.getWindow().getHeight(), mc.options.guiScale().get()});
        int[][] rahmen = new int[2][];
        int[] einheiten = null;
        try {
            context.getInput().resizeWindow(1920, 1080);
            for (int i = 0; i < 2; i++) {
                int gs = 2 + 2 * i;
                context.runOnClient(mc -> {
                    mc.options.guiScale().set(gs);
                    mc.resizeGui();
                });
                context.waitTicks(5);
                int echt = context.computeOnClient(mc -> mc.getWindow().getGuiScale());
                int b = context.computeOnClient(mc -> mc.getWindow().getGuiScaledWidth()), h = context.computeOnClient(mc -> mc.getWindow().getGuiScaledHeight());
                if (echt != gs) {
                    throw new AssertionError("GUI-Massstab " + echt + " statt " + gs);
                }
                context.getInput().setCursorPos(10.0 * gs, 10.0 * gs);
                context.waitTicks(10);
                context.getInput().setCursorPos(b / 2.0 * gs, (h / 2.0 - 24) * gs);
                context.waitTicks(12);
                Path bild = context.takeScreenshot(TestScreenshotOptions.of("tafel-1080-gs" + gs).disableCounterPrefix());
                rahmen[i] = kastenDerFarbe(bild, TAFEL_LINIE);
                if (gs == 2) {
                    einheiten = context.computeOnClient(mc -> ((Karte) mc.gui.screen()).tafelKasten());
                }
            }
        } finally {
            context.getInput().resizeWindow(vorher[0], vorher[1]);
            context.runOnClient(mc -> {
                mc.options.guiScale().set(vorher[2]);
                mc.resizeGui();
            });
            context.waitTicks(5);
        }
        // Bei GS 2 wie bisher: Die innere Linie liegt 1 Einheit innen, je Einheit 2 Pixel.
        int breite2 = rahmen[0] == null ? -1 : rahmen[0][2] - rahmen[0][0] + 1, breite4 = rahmen[1] == null ? -1 : rahmen[1][2] - rahmen[1][0] + 1;
        int hoehe2 = rahmen[0] == null ? -1 : rahmen[0][3] - rahmen[0][1] + 1, hoehe4 = rahmen[1] == null ? -1 : rahmen[1][3] - rahmen[1][1] + 1;
        if (einheiten == null || Math.abs(breite2 - (einheiten[2] - 2) * 2) > 1 || Math.abs(breite4 - breite2) > 1 || Math.abs(hoehe4 - hoehe2) > 1) {
            throw new AssertionError("Tafel bei 1920 × 1080: GS 2 " + breite2 + " × " + hoehe2 + " Pixel, GS 4 " + breite4 + " × " + hoehe4
                    + " Pixel, erwartet beide gleich und bei GS 2 " + (einheiten == null ? "?" : (einheiten[2] - 2) * 2) + " breit");
        }
    }

    /** Der Kasten {links, oben, rechts, unten} aller Pixel genau in {@code farbe} im ganzen Bild, oder null. */
    private static int[] kastenDerFarbe(Path bild, int farbe) {
        BufferedImage b;
        try {
            b = ImageIO.read(bild.toFile());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        int[] k = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (int y = 0; y < b.getHeight(); y++) {
            for (int x = 0; x < b.getWidth(); x++) {
                if ((b.getRGB(x, y) & 0xFFFFFF) == farbe) {
                    k[0] = Math.min(k[0], x);
                    k[1] = Math.min(k[1], y);
                    k[2] = Math.max(k[2], x);
                    k[3] = Math.max(k[3], y);
                }
            }
        }
        return k[0] == Integer.MAX_VALUE ? null : k;
    }

    /** Die Farben der Bilder im Test; das Banner hat eine eigene, so findet es der Test im Bild. */
    private static final int ANKER = 0x2E4A8C, BANNER = 0x8C2E4A;

    /**
     * Eine Stufe gröber steht das Banner woanders, aber gleich gross: feste Grösse nach 0097. Danach
     * wieder die Stufe von vorher.
     */
    private static void gleichGrossAufZweiStufen(ClientGameTestContext context, Path vorher) {
        int k = context.computeOnClient(mc -> mc.getWindow().getGuiScale());
        int breite = context.computeOnClient(mc -> mc.getWindow().getGuiScaledWidth());
        int hoehe = context.computeOnClient(mc -> mc.getWindow().getGuiScaledHeight());
        context.getInput().setCursorPos(breite / 2.0 * k, hoehe / 2.0 * k);
        context.getInput().scroll(-1);
        context.waitTicks(20);
        Path grob = context.takeScreenshot(TestScreenshotOptions.of("orte-karte-grob").disableCounterPrefix());
        context.getInput().scroll(1);
        context.waitTicks(20);
        int[] a = kasten(vorher, BANNER), b = kasten(grob, BANNER);
        if (a == null || b == null || a[2] - a[0] != b[2] - b[0] || a[3] - a[1] != b[3] - b[1] || a[0] == b[0] && a[1] == b[1]) {
            throw new AssertionError("Banner nicht gleich gross auf zwei Stufen: " + Arrays.toString(a) + " " + Arrays.toString(b));
        }
        // Das Feld des Banners ohne den gelben Rand, 19 × 38 Pixel des Bilds, je Pixel ganze Pixel des Schirms.
        int f = Ebenen.faktor(21, 40, k);
        if (a[2] - a[0] != 19 * f || a[3] - a[1] != 38 * f) {
            throw new AssertionError("Banner nicht " + f + " Pixel je Pixel des Bilds: " + Arrays.toString(a));
        }
    }

    /** Der Kasten {x0, y0, x1, y1} aller Pixel genau in der Farbe {@code rgb}; null, wenn keins sie hat. */
    private static int[] kasten(Path bild, int rgb) {
        try {
            BufferedImage b = ImageIO.read(bild.toFile());
            int[] k = {Integer.MAX_VALUE, Integer.MAX_VALUE, -1, -1};
            for (int y = 0; y < b.getHeight(); y++) {
                for (int x = 0; x < b.getWidth(); x++) {
                    if ((b.getRGB(x, y) & 0xFFFFFF) == rgb) {
                        k[0] = Math.min(k[0], x);
                        k[1] = Math.min(k[1], y);
                        k[2] = Math.max(k[2], x + 1);
                        k[3] = Math.max(k[3], y + 1);
                    }
                }
            }
            return k[2] < 0 ? null : k;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Ein Kopf 8 × 8 wie vom Plugin, im Schachbrett aus Magenta und Cyan, die sonst nirgends auf der Karte stehen; sein Name ist sein SHA-256. */
    private static final int KOPF_A = 0xFF00FF, KOPF_B = 0x00FFFF;
    private static final byte[] KOPF_PNG = kopfPng();
    private static final String KOPF = sha256(KOPF_PNG);

    private static byte[] kopfPng() {
        BufferedImage b = new BufferedImage(8, 8, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 8; x++) {
                b.setRGB(x, y, 0xFF000000 | ((x + y) % 2 == 0 ? KOPF_A : KOPF_B));
            }
        }
        ByteArrayOutputStream aus = new ByteArrayOutputStream();
        try {
            ImageIO.write(b, "png", aus);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return aus.toByteArray();
    }

    private static String sha256(byte[] daten) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(daten));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Zwei Nadeln weit weg von den Orten: eine mit Kopf, eine mit einem Kopf, den der Server nicht hat. */
    private static final String KOEPFE = """
            {"v":1,"typ":"ebene","id":"test:koepfe","version":"1","teil":1,"teile":1,"objects":[
              {"type":"pin","id":"haendlerin","at":[200.5,200.5],"name":"Händlerin","head":"%s"},
              {"type":"pin","id":"wache","at":[240.5,200.5],"name":"Wache","head":"%s"}
            ]}""".formatted(KOPF, "f".repeat(64));

    /**
     * Köpfe an Nadeln: Mit geladenem Kopf steht auf der Vollbildkarte das Gesicht mittig auf dem Fuss, ein Pixel je Einheit,
     * also je Farbe des Schachbretts 32 Einheiten im Quadrat; mit fehlendem bleibt die Nadel, und der Kasten folgt dem, was
     * steht. Angeheftet steht das Gesicht auch auf der Minimap. Siehe docs/ebenen.md, „Köpfe“.
     */
    private static void koepfe(ClientGameTestContext context, TestServerContext server) {
        context.runOnClient(mc -> mc.gui.setScreen(new Karte(Satz.lies(testsatz()))));
        context.waitFor(mc -> Symbole.INSTANZ.kopf(KOPF) != null, 600);
        context.runOnClient(mc -> ((Karte) mc.gui.screen()).zeige(200, 200));
        context.waitTicks(20);
        int[] f = context.computeOnClient(mc -> new int[] {mc.getWindow().getGuiScale(), mc.getWindow().getWidth(), mc.getWindow().getHeight()});
        int gs = f[0];
        Path bild = context.takeScreenshot(TestScreenshotOptions.of("koepfe-karte").disableCounterPrefix());
        try {
            BufferedImage b = ImageIO.read(bild.toFile());
            int a = 0, c = 0;
            // Um die Mitte, wo der Fuss der Händlerin steht, 12 Einheiten zu jeder Seite.
            for (int y = f[2] / 2 - 12 * gs; y < f[2] / 2 + 12 * gs; y++) {
                for (int x = f[1] / 2 - 12 * gs; x < f[1] / 2 + 12 * gs; x++) {
                    int p = b.getRGB(x, y) & 0xFFFFFF;
                    a += p == KOPF_A ? 1 : 0;
                    c += p == KOPF_B ? 1 : 0;
                }
            }
            if (a != 32 * gs * gs || c != 32 * gs * gs) {
                throw new AssertionError("Kopf auf der Vollbildkarte: " + a + " und " + c + " Pixel je Farbe statt je " + 32 * gs * gs);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        // Der Kasten: mit Kopf das Gesicht samt Rand um den Fuss, ohne Kopf das Schild in medium, 23 hoch über dem Fuss.
        float[][] kaesten = context.computeOnClient(mc -> Ebenen.INSTANZ.nadeln("test:koepfe").stream()
                .map(o -> Ebenen.kasten(mc.font, o, gs, 1)).toArray(float[][]::new));
        if (kaesten.length != 2 || kaesten[0][1] != -Ebenen.KOPF_HALB || kaesten[1][1] != -23) {
            throw new AssertionError("Kästen der Köpfe: " + Arrays.deepToString(kaesten));
        }
        context.runOnClient(mc -> {
            mc.gui.setScreen(null);
            Wegpunkte.INSTANZ.umschaltenNadel("test:koepfe", "haendlerin");
        });
        BufferedImage minimap = minimapBei(context, server, 200.5, 206.5, "koepfe-minimap");
        int a = 0, c = 0;
        for (int y = 0; y < minimap.getHeight(); y++) {
            for (int x = 0; x < minimap.getWidth(); x++) {
                int p = minimap.getRGB(x, y) & 0xFFFFFF;
                a += p == KOPF_A ? 1 : 0;
                c += p == KOPF_B ? 1 : 0;
            }
        }
        if (a == 0 || c == 0) {
            throw new AssertionError("Angehefteter Kopf nicht auf der Minimap: " + a + " und " + c + " Pixel");
        }
        context.runOnClient(mc -> Wegpunkte.INSTANZ.umschaltenNadel("test:koepfe", "haendlerin"));
        // Zurück, wo die übrigen Szenen den Spieler erwarten.
        server.runCommand("tp @a 0.5 -30 0.5 0 90");
        context.waitFor(mc -> mc.player != null && Math.abs(mc.player.getX() - 0.5) < 0.1 && Minimap.INSTANZ.fertig(), 600);
    }

    /** Ein Server auf 127.0.0.1, der die Bilder unter /tiles/layers/test/images/ ausliefert. */
    private static HttpServer bilderServer(Map<String, byte[]> dateien) {
        return bilderServer(dateien, Map.of());
    }

    /** Wie oben, dazu die Sprites der Banner und ihr {@code satz.json} unter {@code layers/test/banner/}, je Pfad dahinter. */
    private static HttpServer bilderServer(Map<String, byte[]> dateien, Map<String, byte[]> banner) {
        try {
            HttpServer s = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            s.createContext("/tiles/layers/test/banner/", austausch -> {
                byte[] inhalt = banner.get(austausch.getRequestURI().getPath().substring("/tiles/layers/test/banner/".length()));
                if (inhalt == null) {
                    austausch.sendResponseHeaders(404, -1);
                } else {
                    austausch.sendResponseHeaders(200, inhalt.length);
                    austausch.getResponseBody().write(inhalt);
                }
                austausch.close();
            });
            // Köpfe unter koepfe/ in der Wurzel, je Name im selben Verzeichnis der Dateien.
            s.createContext("/tiles/koepfe/", austausch -> {
                byte[] inhalt = dateien.get(austausch.getRequestURI().getPath().substring("/tiles/".length()));
                if (inhalt == null) {
                    austausch.sendResponseHeaders(404, -1);
                } else {
                    austausch.sendResponseHeaders(200, inhalt.length);
                    austausch.getResponseBody().write(inhalt);
                }
                austausch.close();
            });
            s.createContext("/tiles/layers/test/images/", austausch -> {
                String pfad = austausch.getRequestURI().getPath();
                byte[] inhalt = dateien.get(pfad.substring(pfad.lastIndexOf('/') + 1));
                if (inhalt == null) {
                    austausch.sendResponseHeaders(404, -1);
                } else {
                    austausch.getResponseHeaders().set("Content-Type", "image/png");
                    austausch.sendResponseHeaders(200, inhalt.length);
                    austausch.getResponseBody().write(inhalt);
                }
                austausch.close();
            });
            s.start();
            return s;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Ein PNG: ein Feld in der Farbe {@code rgb} mit gelbem Rand und Querstreifen, etwa ein Banner. */
    private static byte[] bild(int breite, int hoehe, int rgb) {
        BufferedImage b = new BufferedImage(breite, hoehe, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = b.createGraphics();
        g.setColor(new Color(rgb));
        g.fillRect(0, 0, breite, hoehe);
        g.setColor(new Color(0xE8C547));
        g.drawRect(0, 0, breite - 1, hoehe - 1);
        g.fillRect(0, hoehe / 3, breite, Math.max(1, hoehe / 8));
        g.dispose();
        ByteArrayOutputStream aus = new ByteArrayOutputStream();
        try {
            ImageIO.write(b, "png", aus);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return aus.toByteArray();
    }

    /**
     * Flächen, Kreis und Linie einer Ebene, der Kreis und eine eigene Region angeheftet: die Minimap
     * genordet und gedreht mit „uhr“ bei 4 px und Zoom 4, dann die Vollbildkarte.
     * Siehe docs/ebenen.md, „Flächen, Kreise und Linien“,
     * und docs/wegpunkte.md, „Anheften“.
     */
    private static void formen(ClientGameTestContext context, TestServerContext server) {
        context.runOnClient(mc -> {
            Ebenen.INSTANZ.empfange(JsonParser.parseString("""
                    {"v":1,"typ":"ebenen","jetzt":1,"ebenen":[{"id":"test:formen","name":{"de":"Formen","en":"Shapes"},
                      "visible":true,"order":1,"version":"1"},{"id":"test:grenzen","name":{"de":"Grenzen","en":"Borders"},
                      "visible":false,"order":2,"version":"1"},{"id":"test:lang","name":{"de":"Grenzen der alten Königreiche",
                      "en":"Borders of the old kingdoms"},"visible":true,"order":3,"version":"1"}]}""").getAsJsonObject());
            Ebenen.Teil t = Ebenen.Teil.lies(FORMEN);
            if (t == null || t.formen().size() != 5) {
                throw new AssertionError("Teil der Formen nicht lesbar");
            }
            Ebenen.INSTANZ.teil(t);
            Wegpunkte.INSTANZ.umschalten("test:formen", "see");
            // Eine eigene Region mit drei Ecken, auf jeder ein Wegpunkt (docs/wegpunkte.md, „Eigene Formen“).
            List<Wegpunkte.Ecke> ecken = new ArrayList<>();
            for (int[] e : DREIECK) {
                Wegpunkte.INSTANZ.setze(Ebenen.UEBERWELT, e[0], e[1]);
                ecken.add(new Wegpunkte.Ecke(e[0], e[1]));
            }
            if (!Wegpunkte.INSTANZ.setzeForm(Ebenen.UEBERWELT, ecken)) {
                throw new AssertionError("Region mit drei Ecken nicht gesetzt");
            }
            Wegpunkte.INSTANZ.umschalten(Wegpunkte.INSTANZ.eigeneFormen().getLast());
            Minimap.INSTANZ.setzeScale(4);
            Minimap.INSTANZ.setzeZoom(4);
        });
        BufferedImage[] teile = new BufferedImage[2];
        for (int i = 0; i < teile.length; i++) {
            boolean gedreht = i == 1;
            server.runCommand("tp @a 0.5 -30 0.5 " + (gedreht ? 30 : 0) + " 90");
            context.runOnClient(mc -> {
                Minimap.INSTANZ.setzeDrehen(gedreht);
                Minimap.INSTANZ.setzeSkin(gedreht ? "rose" : Skin.OHNE);
                Minimap.INSTANZ.setzeVariante("rose", "gold");
                Minimap.INSTANZ.setzeRund(gedreht);
            });
            context.waitFor(mc -> mc.player != null && Math.abs(mc.player.getYRot() - (gedreht ? 30 : 0)) < 0.1f && Minimap.INSTANZ.fertig(), 1200);
            context.waitTicks(2);
            teile[i] = mitRand(context, context.takeScreenshot(TestScreenshotOptions.of("formen-" + i).disableCounterPrefix()));
        }
        Path baum = testsatz();
        context.runOnClient(mc -> mc.gui.setScreen(new Karte(Satz.lies(baum))));
        context.waitTicks(40);
        Path karte = context.takeScreenshot(TestScreenshotOptions.of("formen-karte").disableCounterPrefix());
        // Dieselbe Karte mit offener Liste der Ebenen: „Formen“ an und ganz angeheftet, „Grenzen“ aus, dazu ein langer Name,
        // der nach links über die Karte ragt (docs/vollbildkarte.md, „Ebenen“).
        context.runOnClient(mc -> {
            Kartenlage.ebenenOffen(Downloads.weltOrdner(), true);
            mc.gui.setScreen(new Karte(Satz.lies(baum)));
        });
        context.waitTicks(40);
        Path liste = context.takeScreenshot(TestScreenshotOptions.of("ebenen-liste").disableCounterPrefix());
        context.runOnClient(mc -> Kartenlage.ebenenOffen(Downloads.weltOrdner(), false));
        if (!AUSGABE.isEmpty()) {
            BufferedImage beide = new BufferedImage(teile[0].getWidth() + teile[1].getWidth(),
                    Math.max(teile[0].getHeight(), teile[1].getHeight()), BufferedImage.TYPE_INT_RGB);
            beide.getGraphics().drawImage(teile[0], 0, 0, null);
            beide.getGraphics().drawImage(teile[1], teile[0].getWidth(), 0, null);
            try {
                ImageIO.write(beide, "png", Path.of(AUSGABE, "formen.png").toFile());
                Files.copy(karte, Path.of(AUSGABE, "formen-karte.png"), StandardCopyOption.REPLACE_EXISTING);
                Files.copy(liste, Path.of(AUSGABE, "ebenen-liste.png"), StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        server.runCommand("tp @a 0.5 -30 0.5 0 90");
        context.runOnClient(mc -> {
            mc.gui.setScreen(null);
            Ebenen.INSTANZ.leeren();
            Wegpunkte.INSTANZ.umschalten("test:formen", "see");
            // Die drei Wegpunkte löschen, mit ihnen die Region.
            for (int[] e : DREIECK) {
                Wegpunkte.INSTANZ.punkte().stream().filter(q -> q.x() == e[0] && q.z() == e[1]).findFirst()
                        .ifPresent(Wegpunkte.INSTANZ::loesche);
            }
            Minimap.INSTANZ.setzeDrehen(false);
            Minimap.INSTANZ.setzeSkin(Skin.OHNE);
            Minimap.INSTANZ.setzeRund(false);
        });
        context.waitFor(mc -> mc.player != null && Math.abs(mc.player.getYRot()) < 0.1f && Minimap.INSTANZ.fertig(), 1200);
    }

    /**
     * Namen eigener Regionen im Bogen (mod#150): „Hafenstadt“ ½× und 60° nach oben, „Westmark“ ⅔× und 90° nach unten, angeheftet;
     * die Minimap und die Vollbildkarte. Mit -Pbilder nebeneinander als namen-bogen.png. Siehe docs/wegpunkte.md, „Namen“.
     */
    private static void namenImBogen(ClientGameTestContext context) {
        int vorher = context.computeOnClient(mc -> Wegpunkte.INSTANZ.eigeneFormen().size());
        context.runOnClient(mc -> {
            Wegpunkte w = Wegpunkte.INSTANZ;
            w.setzeForm(Ebenen.UEBERWELT, List.of(new Wegpunkte.Ecke(-34, -26), new Wegpunkte.Ecke(-10, -26), new Wegpunkte.Ecke(-10, -14),
                    new Wegpunkte.Ecke(-34, -14)));
            w.benenne(w.stil(w.eigeneFormen().getLast(), 0.5, 60, 0), "Hafenstadt");
            w.setzeForm(Ebenen.UEBERWELT, List.of(new Wegpunkte.Ecke(6, 2), new Wegpunkte.Ecke(30, 2), new Wegpunkte.Ecke(30, 18),
                    new Wegpunkte.Ecke(6, 18)));
            w.benenne(w.stil(w.eigeneFormen().getLast(), 2.0 / 3, -90, 0), "Westmark");
            w.umschalten(w.eigeneFormen().getLast());
            Minimap.INSTANZ.setzeScale(4);
            Minimap.INSTANZ.setzeZoom(2);
        });
        context.waitFor(mc -> Minimap.INSTANZ.fertig(), 1200);
        context.waitTicks(2);
        BufferedImage minimap = mitRand(context, context.takeScreenshot(TestScreenshotOptions.of("namen-bogen-minimap").disableCounterPrefix()));
        Path baum = testsatz();
        context.runOnClient(mc -> mc.gui.setScreen(new Karte(Satz.lies(baum))));
        context.waitTicks(40);
        Path karte = context.takeScreenshot(TestScreenshotOptions.of("namen-bogen-karte").disableCounterPrefix());
        try {
            if (!AUSGABE.isEmpty()) {
                ImageIO.write(nebeneinander(0, minimap, ImageIO.read(karte.toFile())), "png", Path.of(AUSGABE, "namen-bogen.png").toFile());
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            context.runOnClient(mc -> {
                mc.gui.setScreen(null);
                List<Wegpunkte.EigeneForm> alle = Wegpunkte.INSTANZ.eigeneFormen();
                for (Wegpunkte.EigeneForm f : List.copyOf(alle.subList(vorher, alle.size()))) {
                    Wegpunkte.INSTANZ.loesche(f);
                }
                Minimap.INSTANZ.setzeZoom(2);
            });
        }
    }

    /** Die Minimap rund bei 4 px, dann das Menü über der Szene. Siehe docs/minimap.md, „Bedienung“. */
    private static void menue(ClientGameTestContext context) {
        // Die Maus in die Ecke und ohne Fokus, sonst stünde ein Tooltip oder ein heller Knopf im Bild: Nach Tasten in
        // früheren Tests fokussiert das Spiel beim Öffnen einen Knopf.
        context.getInput().setCursorPos(0, 0);
        context.runOnClient(mc -> Minimap.INSTANZ.setzeRund(true));
        context.waitTicks(2);
        Path rund = context.takeScreenshot(TestScreenshotOptions.of("minimap-rund").disableCounterPrefix());
        context.runOnClient(mc -> {
            // Die Meldung zum Spielmodus läge sonst über den Knöpfen.
            mc.gui.hud.getChat().clearMessages(false);
            mc.gui.setScreen(new Einstellungen());
            mc.gui.screen().setFocused(null);
        });
        context.waitTicks(5);
        Path menue = context.takeScreenshot(TestScreenshotOptions.of("menue").disableCounterPrefix());
        // Das Untermenü „Einstellungen …“, mit Chunklinien an, so zeigt die Minimap daneben die Linien.
        context.runOnClient(mc -> {
            Minimap.INSTANZ.setzeChunklinien(true);
            mc.gui.setScreen(new Anzeige(mc.gui.screen()));
            mc.gui.screen().setFocused(null);
        });
        context.waitTicks(5);
        Path anzeige = context.takeScreenshot(TestScreenshotOptions.of("anzeige").disableCounterPrefix());
        context.runOnClient(mc -> {
            Minimap.INSTANZ.setzeChunklinien(false);
            Minimap.INSTANZ.setzeRund(false);
            mc.gui.setScreen(null);
        });
        try {
            // Das Menü speichert beim Schliessen; spätere Gametests sollen mit der Vorgabe beginnen.
            Files.deleteIfExists(HeroicMap.einstellungen());
            if (!AUSGABE.isEmpty()) {
                schneide(context, rund, Path.of(AUSGABE, "minimap-rund.png"));
                Files.copy(menue, Path.of(AUSGABE, "menue.png"), StandardCopyOption.REPLACE_EXISTING);
                Files.copy(anzeige, Path.of(AUSGABE, "anzeige.png"), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Jede Familie in ihrer ersten Variante eckig und rund nebeneinander, „lettern“ auch aussen, „rose“ auch mit allen Marken
     * in HD, bei 4 px und Zoom 4; dazu das Menü mit dem offenen Wähler. Siehe docs/rahmen.md.
     */
    private static void rahmen(ClientGameTestContext context) {
        String[][] bilder = {{"biom", null}, {"schild", null}, {"rose", null}, {"rose", null, "hd"}, {"lettern", null},
            {"lettern", "tinte_aussen"}};
        for (String[] wahl : bilder) {
            boolean hd = wahl.length > 2;
            String skin = wahl[0] + (wahl[1] == null ? "" : "-aussen") + (hd ? "-hd" : "");
            BufferedImage[] teile = new BufferedImage[2];
            for (int i = 0; i < teile.length; i++) {
                boolean rund = i == 1;
                context.runOnClient(mc -> {
                    Minimap.INSTANZ.setzeSkin(wahl[0]);
                    // Ohne Angabe die erste Variante; „biom“ hat sie je Kategorie.
                    Minimap.INSTANZ.setzeVariante(wahl[0], wahl[1]);
                    Minimap.INSTANZ.setzeRund(rund);
                    for (int m = 0; m < 4 && hd; m++) {
                        if (!Minimap.INSTANZ.hd(m)) {
                            Minimap.INSTANZ.schalteVerzierung(m);
                        }
                    }
                });
                context.waitTicks(2);
                teile[i] = mitRand(context, context.takeScreenshot(TestScreenshotOptions.of("rahmen-" + skin + "-" + i).disableCounterPrefix()));
            }
            if (!AUSGABE.isEmpty()) {
                BufferedImage beide = new BufferedImage(teile[0].getWidth() + teile[1].getWidth(),
                        Math.max(teile[0].getHeight(), teile[1].getHeight()), BufferedImage.TYPE_INT_RGB);
                beide.getGraphics().drawImage(teile[0], 0, 0, null);
                beide.getGraphics().drawImage(teile[1], teile[0].getWidth(), 0, null);
                try {
                    ImageIO.write(beide, "png", Path.of(AUSGABE, "rahmen-" + skin + ".png").toFile());
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }
            // Aus HD über durchsichtig zurück zu Pixel.
            for (int m = 0; m < 4 && hd; m++) {
                int marke = m;
                context.runOnClient(mc -> {
                    Minimap.INSTANZ.schalteVerzierung(marke);
                    Minimap.INSTANZ.schalteVerzierung(marke);
                });
            }
        }
        // Das Menü mit rose/gold: an der Ecke zur Mitte der Griff, ohne den weissen Umriss.
        context.runOnClient(mc -> {
            Minimap.INSTANZ.setzeSkin("rose");
            Minimap.INSTANZ.setzeVariante("rose", "gold");
            Minimap.INSTANZ.setzeRund(false);
            mc.gui.setScreen(new Einstellungen());
        });
        context.waitTicks(5);
        Path menue = context.takeScreenshot(TestScreenshotOptions.of("rahmen-menue").disableCounterPrefix());
        // Der Wähler über dem Menü, wie nach einem Klick auf eine Marke.
        context.runOnClient(mc -> ((Einstellungen) mc.gui.screen()).waehler().oeffne());
        context.waitTicks(3);
        Path waehler = context.takeScreenshot(TestScreenshotOptions.of("rahmen-waehler").disableCounterPrefix());
        context.runOnClient(mc -> ((Einstellungen) mc.gui.screen()).waehler().schliesse());
        context.waitTicks(2);
        // Mit Verzierungen aus stehen die Marken im Menü halb; die Maus auf N macht sie hell und zeigt den Tooltip.
        int gs = context.computeOnClient(mc -> mc.getWindow().getGuiScale());
        Minimap.Rahmen r = context.computeOnClient(mc -> Minimap.INSTANZ.rahmen(mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight()));
        int baender = context.computeOnClient(mc -> Minimap.INSTANZ.skinJetzt().baender());
        context.runOnClient(mc -> Minimap.INSTANZ.setzeVerzierungen(false));
        context.getInput().setCursorPos((r.x() + r.seite() / 2.0) * gs, (r.y() + baender / 2.0) * gs);
        context.waitTicks(5);
        Path halb = context.takeScreenshot(TestScreenshotOptions.of("rahmen-menue-halb").disableCounterPrefix());
        context.getInput().setCursorPos(0, 0);
        context.runOnClient(mc -> {
            mc.gui.setScreen(null);
            Minimap.INSTANZ.setzeVerzierungen(true);
            Minimap.INSTANZ.setzeSkin(Skin.OHNE);
        });
        try {
            // Das Menü speichert beim Schliessen; spätere Gametests sollen mit der Vorgabe beginnen.
            Files.deleteIfExists(HeroicMap.einstellungen());
            if (!AUSGABE.isEmpty()) {
                Files.copy(menue, Path.of(AUSGABE, "rahmen-menue.png"), StandardCopyOption.REPLACE_EXISTING);
                Files.copy(waehler, Path.of(AUSGABE, "rahmen-waehler.png"), StandardCopyOption.REPLACE_EXISTING);
                Files.copy(halb, Path.of(AUSGABE, "rahmen-menue-halb.png"), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Die runde Minimap ohne Rahmen bei GUI-Massstab 1 und 2, ungedreht: der Rand, Pixel für Pixel.
     * Siehe docs/minimap.md, „Form“.
     */
    private static void umriss(ClientGameTestContext context) {
        int vorher = context.computeOnClient(mc -> mc.options.guiScale().get());
        for (int gs : new int[] {1, 2}) {
            context.runOnClient(mc -> {
                Minimap.INSTANZ.setzeRund(true);
                mc.options.guiScale().set(gs);
                mc.resizeGui();
            });
            context.waitFor(mc -> Minimap.INSTANZ.fertig(), 1200);
            context.waitTicks(2);
            BufferedImage bild = mitRand(context, context.takeScreenshot(TestScreenshotOptions.of("rund-gs" + gs).disableCounterPrefix()));
            if (!AUSGABE.isEmpty()) {
                try {
                    ImageIO.write(bild, "png", Path.of(AUSGABE, "rund-gs" + gs + ".png").toFile());
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }
        }
        context.runOnClient(mc -> {
            Minimap.INSTANZ.setzeRund(false);
            mc.options.guiScale().set(vorher);
            mc.resizeGui();
        });
        context.waitFor(mc -> Minimap.INSTANZ.fertig(), 1200);
    }

    /**
     * Die drehende Minimap bei Gier 30, mit Chunklinien: eckig ohne Rahmen, rund mit „uhr“, eckig mit
     * „kompass“, die Marken gedreht, zuletzt „kompass“ ohne Marken, nebeneinander. Siehe
     * docs/minimap.md, „Drehen“.
     */
    private static void drehen(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("tp @a 0.5 -30 0.5 30 90");
        String[][] arten = {{Skin.OHNE, "eckig", "an"}, {"rose/gold", "rund", "an"}, {"rose/silber", "eckig", "an"}, {"rose/silber", "eckig", "aus"}};
        BufferedImage[] teile = new BufferedImage[arten.length];
        for (int i = 0; i < arten.length; i++) {
            String[] skin = arten[i][0].split("/");
            boolean rund = arten[i][1].equals("rund"), verzierungen = arten[i][2].equals("an");
            context.runOnClient(mc -> {
                Minimap.INSTANZ.setzeDrehen(true);
                Minimap.INSTANZ.setzeChunklinien(true);
                Minimap.INSTANZ.setzeSkin(skin[0]);
                if (skin.length > 1) {
                    Minimap.INSTANZ.setzeVariante(skin[0], skin[1]);
                }
                Minimap.INSTANZ.setzeRund(rund);
                Minimap.INSTANZ.setzeVerzierungen(verzierungen);
            });
            context.waitFor(mc -> mc.player != null && Math.abs(mc.player.getYRot() - 30) < 0.1f && Minimap.INSTANZ.fertig(), 1200);
            context.waitTicks(2);
            teile[i] = mitRand(context, context.takeScreenshot(TestScreenshotOptions.of("drehen-" + i).disableCounterPrefix()));
        }
        if (!AUSGABE.isEmpty()) {
            int breite = 0, hoehe = 0;
            for (BufferedImage t : teile) {
                breite += t.getWidth();
                hoehe = Math.max(hoehe, t.getHeight());
            }
            BufferedImage alle = new BufferedImage(breite, hoehe, BufferedImage.TYPE_INT_RGB);
            int x = 0;
            for (BufferedImage t : teile) {
                alle.getGraphics().drawImage(t, x, 0, null);
                x += t.getWidth();
            }
            try {
                ImageIO.write(alle, "png", Path.of(AUSGABE, "drehen.png").toFile());
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        server.runCommand("tp @a 0.5 -30 0.5 0 90");
        context.runOnClient(mc -> {
            Minimap.INSTANZ.setzeDrehen(false);
            Minimap.INSTANZ.setzeChunklinien(false);
            Minimap.INSTANZ.setzeSkin(Skin.OHNE);
            Minimap.INSTANZ.setzeRund(false);
            Minimap.INSTANZ.setzeVerzierungen(true);
        });
        context.waitFor(mc -> mc.player != null && Math.abs(mc.player.getYRot()) < 0.1f && Minimap.INSTANZ.fertig(), 1200);
    }

    /**
     * Das ganze Fenster bei 854 × 480 und 1280 × 720, beide bei GUI-Massstab 2, halb so gross
     * nebeneinander: Die Minimap ist im grösseren anderthalbmal so gross. Siehe docs/minimap.md, „Bedienung“.
     */
    private static void fenster(ClientGameTestContext context) {
        int[] vorher = context.computeOnClient(mc -> new int[] {mc.getWindow().getWidth(), mc.getWindow().getHeight(), mc.options.guiScale().get()});
        int[][] groessen = {{854, 480}, {1280, 720}};
        BufferedImage[] teile = new BufferedImage[groessen.length];
        int[] seiten = new int[groessen.length];
        for (int i = 0; i < groessen.length; i++) {
            context.getInput().resizeWindow(groessen[i][0], groessen[i][1]);
            context.runOnClient(mc -> {
                mc.options.guiScale().set(2);
                mc.resizeGui();
            });
            context.waitFor(mc -> Minimap.INSTANZ.fertig(), 1200);
            context.waitTicks(2);
            seiten[i] = context.computeOnClient(mc -> Minimap.INSTANZ.rahmen(mc.getWindow().getGuiScaledWidth(),
                    mc.getWindow().getGuiScaledHeight()).seite());
            Path bild = context.takeScreenshot(TestScreenshotOptions.of("fenster-" + i).disableCounterPrefix());
            try {
                BufferedImage ganz = ImageIO.read(bild.toFile());
                teile[i] = new BufferedImage(ganz.getWidth() / 2, ganz.getHeight() / 2, BufferedImage.TYPE_INT_RGB);
                teile[i].getGraphics().drawImage(ganz, 0, 0, teile[i].getWidth(), teile[i].getHeight(), null);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        context.getInput().resizeWindow(vorher[0], vorher[1]);
        context.runOnClient(mc -> {
            mc.options.guiScale().set(vorher[2]);
            mc.resizeGui();
        });
        context.waitFor(mc -> Minimap.INSTANZ.fertig(), 1200);
        if (Math.abs(seiten[1] - seiten[0] * 1.5) > 1) {
            throw new AssertionError("Seite " + seiten[0] + " bei 854 × 480, " + seiten[1] + " bei 1280 × 720");
        }
        if (!AUSGABE.isEmpty()) {
            try {
                ImageIO.write(nebeneinander(0, teile), "png", Path.of(AUSGABE, "minimap-fenster.png").toFile());
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }

    /**
     * Nur mit -Pbilder: „biom“ und „lettern“ innen und aussen bei GUI-Massstab 2 und 4, je eckig und rund, genordet und bei
     * Gier 30 gedreht, nebeneinander als {@code ausrichtung-<skin>-gs<k>.png}. Bilder für den User, nicht für die Doku. Siehe
     * docs/entscheidungen/0041-ausrichtung-der-marken.md.
     */
    private static void ausrichtung(ClientGameTestContext context, TestServerContext server) {
        if (AUSGABE.isEmpty()) {
            return;
        }
        server.runCommand("tp @a 0.5 -30 0.5 30 90");
        context.waitFor(mc -> mc.player != null && Math.abs(mc.player.getYRot() - 30) < 0.1f, 200);
        int vorher = context.computeOnClient(mc -> mc.options.guiScale().get());
        String[][] skins = {{"biom", null}, {"lettern", "tinte_innen"}, {"lettern", "tinte_aussen"}};
        for (int gs : new int[] {2, 4}) {
            for (String[] skin : skins) {
                String name = "ausrichtung-" + skin[0] + (skin[1] == null ? "" : "-" + skin[1]) + "-gs" + gs;
                BufferedImage[] teile = new BufferedImage[4];
                for (int i = 0; i < teile.length; i++) {
                    boolean rund = i >= 2, drehen = (i & 1) != 0;
                    context.runOnClient(mc -> {
                        mc.options.guiScale().set(gs);
                        mc.resizeGui();
                        Minimap.INSTANZ.setzeSkin(skin[0]);
                        Minimap.INSTANZ.setzeVariante(skin[0], skin[1]);
                        Minimap.INSTANZ.setzeRund(rund);
                        Minimap.INSTANZ.setzeDrehen(drehen);
                        Minimap.INSTANZ.setzeChunklinien(false);
                    });
                    context.waitFor(mc -> Minimap.INSTANZ.fertig(), 1200);
                    context.waitTicks(2);
                    teile[i] = mitRand(context, context.takeScreenshot(TestScreenshotOptions.of(name + "-" + i).disableCounterPrefix()));
                }
                BufferedImage alle = new BufferedImage(4 * teile[0].getWidth(), teile[0].getHeight(), BufferedImage.TYPE_INT_RGB);
                for (int i = 0; i < teile.length; i++) {
                    alle.getGraphics().drawImage(teile[i], i * teile[0].getWidth(), 0, null);
                }
                try {
                    ImageIO.write(alle, "png", Path.of(AUSGABE, name + ".png").toFile());
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }
        }
        // Zurück wie nach drehen: Gier 0, ohne Rahmen, genordet, eckig.
        server.runCommand("tp @a 0.5 -30 0.5 0 90");
        context.runOnClient(mc -> {
            mc.options.guiScale().set(vorher);
            mc.resizeGui();
            Minimap.INSTANZ.setzeDrehen(false);
            Minimap.INSTANZ.setzeSkin(Skin.OHNE);
            Minimap.INSTANZ.setzeRund(false);
        });
        context.waitFor(mc -> mc.player != null && Math.abs(mc.player.getYRot()) < 0.1f && Minimap.INSTANZ.fertig(), 1200);
    }

    /** Die Minimap samt Ornamenten: ihr Rahmen und so viel darum, wie sie Abstand zum Rand hält. */
    private static BufferedImage mitRand(ClientGameTestContext context, Path bild) {
        int[] r = context.computeOnClient(mc -> {
            Minimap.Rahmen ra = Minimap.INSTANZ.rahmen(mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
            return new int[] {mc.getWindow().getGuiScale(), ra.x(), ra.y(), ra.seite(), Minimap.INSTANZ.rand()};
        });
        int gs = r[0], m = r[4];
        try {
            return ImageIO.read(bild.toFile()).getSubimage((r[1] - m) * gs, (r[2] - m) * gs, (r[3] + 2 * m) * gs, (r[3] + 2 * m) * gs);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Legt den Testsatz aus den Ressourcen unter heroicmap/test/beispiel an und gibt den Baum zurück. */
    static Path testsatz() {
        Path baum = FabricLoader.getInstance().getGameDir().resolve(HeroicMap.ID).resolve("test").resolve("beispiel");
        try {
            testsatz(baum.resolve("4"));
            Satz.schreibe(baum, "Beispiel", "minecraft:overworld", 4);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return baum;
    }

    /** Legt Kacheln und map.json des Testsatzes in den Ordner {@code massstab}: 256 Pixel, Massstab 4, Stufen 0 bis 2 um den Ursprung. */
    static void testsatz(Path massstab) throws IOException {
        for (String datei : liste()) {
            Path ziel = massstab.resolve(datei);
            Files.createDirectories(ziel.getParent());
            try (InputStream rein = Bilder.class.getResourceAsStream("/satz/4/" + datei)) {
                Files.copy(rein, ziel, StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }

    /** Türen in vier Richtungen, offen, aus Eisen; Truhen einzeln und doppelt, Ender- und Fallentruhe, ein Fass als Gegenprobe. */
    private static final String[] TUEREN = {
        "setblock -40 -60 0 oak_door[facing=north,half=lower]", "setblock -40 -59 0 oak_door[facing=north,half=upper]",
        "setblock -38 -60 0 oak_door[facing=east,half=lower]", "setblock -38 -59 0 oak_door[facing=east,half=upper]",
        "setblock -36 -60 0 oak_door[facing=south,half=lower]", "setblock -36 -59 0 oak_door[facing=south,half=upper]",
        "setblock -34 -60 0 oak_door[facing=west,half=lower]", "setblock -34 -59 0 oak_door[facing=west,half=upper]",
        "setblock -32 -60 0 iron_door[facing=north,half=lower]", "setblock -32 -59 0 iron_door[facing=north,half=upper]",
        "setblock -30 -60 0 spruce_door[facing=north,half=lower,open=true]", "setblock -30 -59 0 spruce_door[facing=north,half=upper,open=true]",
        "setblock -40 -60 4 chest[facing=south]",
        "setblock -38 -60 4 chest[facing=south,type=right]", "setblock -37 -60 4 chest[facing=south,type=left]",
        "setblock -35 -60 4 ender_chest[facing=south]",
        "setblock -33 -60 4 trapped_chest[facing=south]",
        "setblock -31 -60 4 barrel[facing=up]",
        // Ein Stück Dorf: Zaun mit Tor, Fackeln, Laterne auf dem Zaun, Scheiben, Gitter, Mauer, Falltüren offen und zu.
        "fill -40 -60 8 -31 -60 8 oak_fence", "setblock -35 -60 8 oak_fence_gate[facing=south]", "setblock -38 -59 8 lantern",
        "setblock -40 -60 10 torch", "setblock -37 -60 10 torch", "setblock -34 -60 10 torch", "setblock -31 -60 10 torch",
        "fill -40 -60 12 -37 -60 12 glass_pane", "fill -35 -60 12 -32 -60 12 iron_bars", "fill -40 -60 14 -37 -60 14 cobblestone_wall",
        "setblock -35 -60 14 oak_trapdoor[facing=north,half=bottom,open=false]",
        "setblock -33 -60 14 oak_trapdoor[facing=north,half=bottom,open=true]",
    };

    /**
     * Die Strahlen zweier angehefteter Wegpunkte in der Welt, im Blick von Osten über die Szene; die
     * Minimap aus. Siehe docs/wegpunkte.md, „Strahl“.
     */
    private static void strahl(ClientGameTestContext context, TestServerContext server) {
        context.runOnClient(mc -> {
            Wegpunkte.INSTANZ.setze(Ebenen.UEBERWELT, 6, -3);
            Wegpunkte.INSTANZ.setze(Ebenen.UEBERWELT, -8, 3);
            for (Wegpunkte.Punkt p : List.copyOf(Wegpunkte.INSTANZ.punkte())) {
                Wegpunkte.INSTANZ.umschalten(p);
            }
            Minimap.INSTANZ.setzeSichtbar(false);
        });
        server.runCommand("tp @a 22.5 -56 -1.5 90 8");
        context.waitFor(mc -> mc.player != null && Math.abs(mc.player.getX() - 22.5) < 0.1, 200);
        context.waitTicks(20);
        Path bild = context.takeScreenshot(TestScreenshotOptions.of("strahl").disableCounterPrefix());
        if (!AUSGABE.isEmpty()) {
            try {
                Files.copy(bild, Path.of(AUSGABE, "strahl.png"), StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        server.runCommand("tp @a 0.5 -30 0.5 0 90");
        context.runOnClient(mc -> {
            Wegpunkte.INSTANZ.leeren();
            Minimap.INSTANZ.setzeSichtbar(true);
        });
        context.waitFor(mc -> mc.player != null && Math.abs(mc.player.getX() - 0.5) < 0.1 && Minimap.INSTANZ.fertig(), 1200);
    }

    /**
     * Der Schleier einer angehefteten eigenen Region aus Wegpunkten am Hang, dazu der Strahl eines angehefteten
     * Wegpunkts, im Blick von Südwesten; die Minimap aus. Der Hang steht östlich der Szene und geht danach
     * wieder weg. Siehe docs/wegpunkte.md, „Schleier“.
     */
    private static void schleier(ClientGameTestContext context, TestServerContext server) {
        // Eine Treppe aus Gras nach Osten, je zwei Blöcke eine Stufe höher.
        for (int i = 0; i < 8; i++) {
            server.runCommand("fill " + (44 + 2 * i) + " -60 -8 60 " + (-60 + i) + " 8 grass_block");
        }
        context.runOnClient(mc -> {
            // Eine eigene Region mit vier Ecken, auf jeder ein Wegpunkt (docs/wegpunkte.md, „Eigene Formen“).
            List<Wegpunkte.Ecke> ecken = new ArrayList<>();
            for (int[] e : new int[][] {{38, -4}, {56, -4}, {56, 4}, {38, 4}}) {
                Wegpunkte.INSTANZ.setze(Ebenen.UEBERWELT, e[0], e[1]);
                ecken.add(new Wegpunkte.Ecke(e[0], e[1]));
            }
            if (!Wegpunkte.INSTANZ.setzeForm(Ebenen.UEBERWELT, ecken)) {
                throw new AssertionError("Region mit vier Ecken nicht gesetzt");
            }
            Wegpunkte.INSTANZ.umschalten(Wegpunkte.INSTANZ.eigeneFormen().getLast());
            Wegpunkte.INSTANZ.setze(Ebenen.UEBERWELT, 50, 0);
            Wegpunkte.INSTANZ.umschalten(Wegpunkte.INSTANZ.punkte().getLast());
            Minimap.INSTANZ.setzeSichtbar(false);
        });
        server.runCommand("tp @a 30.5 -50 16.5 -125 22");
        context.waitFor(mc -> mc.player != null && Math.abs(mc.player.getX() - 30.5) < 0.1, 200);
        context.waitFor(mc -> Schleier.INSTANZ.vierecke() > 0, 200);
        context.waitTicks(20);
        Path bild = context.takeScreenshot(TestScreenshotOptions.of("schleier").disableCounterPrefix());
        if (!AUSGABE.isEmpty()) {
            try {
                Files.copy(bild, Path.of(AUSGABE, "schleier.png"), StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        // Der Regler auf 16 Blöcke: dieselben Vierecke, nur höher, unten zu 90 % deckend (docs/wegpunkte.md, „Schleier“).
        int vierecke = context.computeOnClient(mc -> Schleier.INSTANZ.vierecke());
        context.runOnClient(mc -> Minimap.INSTANZ.setzeSchleier(Schleier.MAX_HOEHE));
        context.waitFor(mc -> Schleier.INSTANZ.vierecke() > 0 && Schleier.INSTANZ.hoch(0) == Schleier.MAX_HOEHE, 200);
        context.waitTicks(5);
        Path hoch = context.takeScreenshot(TestScreenshotOptions.of("schleier-16").disableCounterPrefix());
        if (!AUSGABE.isEmpty()) {
            try {
                Files.copy(hoch, Path.of(AUSGABE, "schleier-16.png"), StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        String falsch = context.computeOnClient(mc -> {
            int n = Schleier.INSTANZ.vierecke();
            for (int i = 0; i < n; i++) {
                if (Schleier.INSTANZ.hoch(i) != Schleier.MAX_HOEHE || Schleier.INSTANZ.unten(i) >>> 24 != Math.round(Schleier.MAX_DECKUNG * 255)) {
                    return "Viereck " + i + ": " + Schleier.INSTANZ.hoch(i) + " hoch, Alpha unten " + (Schleier.INSTANZ.unten(i) >>> 24);
                }
            }
            return n == vierecke ? null : n + " Vierecke statt " + vierecke;
        });
        context.runOnClient(mc -> Minimap.INSTANZ.setzeSchleier(Schleier.HOEHE));
        if (falsch != null) {
            throw new AssertionError("Schleier auf 16 Blöcken: " + falsch);
        }
        server.runCommand("fill 44 -60 -8 60 -53 8 air");
        server.runCommand("tp @a 0.5 -30 0.5 0 90");
        context.runOnClient(mc -> {
            Wegpunkte.INSTANZ.leeren();
            Minimap.INSTANZ.setzeSichtbar(true);
        });
        context.waitFor(mc -> mc.player != null && Math.abs(mc.player.getX() - 0.5) < 0.1 && Minimap.INSTANZ.fertig(), 1200);
    }

    /**
     * Türen, Truhen und ein Stück Dorf westlich der Szene auf der Minimap bei 1, 2 und 4 px, je Zoom 4,
     * genordet und eckig (mod#80). Siehe docs/minimap.md, „Flächen und Pixel“,
     * und docs/minimap.md, „Blockentities“.
     */
    private static void tueren(ClientGameTestContext context, TestServerContext server) {
        for (String befehl : TUEREN) {
            server.runCommand(befehl);
        }
        int[] scales = {1, 2, 4};
        BufferedImage[] teile = new BufferedImage[scales.length];
        for (int i = 0; i < scales.length; i++) {
            int scale = scales[i];
            context.runOnClient(mc -> {
                Minimap.INSTANZ.setzeScale(scale);
                Minimap.INSTANZ.setzeZoom(4);
            });
            teile[i] = minimapBei(context, server, -34.5, 7.5, "tueren-" + scale + "px");
        }
        // Bei 2 px trafen die Türen keine Mitte eines Pixels und fehlten ganz (mod#80). Ihre Reihe z = 0 liegt 7,5 Blöcke
        // nördlich der Mitte, bei Zoom 4 und GS 2 also 60 Pixel darüber; dort muss etwas anderes als Gras stehen.
        int gs = context.computeOnClient(mc -> mc.getWindow().getGuiScale()), nichtGras = 0;
        BufferedImage zwei = teile[1];
        int my = zwei.getHeight() / 2 - Math.round(7.5f * 4 * gs), mx = zwei.getWidth() / 2;
        for (int y = my - 2 * gs; y <= my + 2 * gs; y++) {
            for (int x = mx - 6 * 4 * gs; x <= mx + 5 * 4 * gs; x++) {
                int rgb = zwei.getRGB(x, y), r = rgb >> 16 & 0xFF, g = rgb >> 8 & 0xFF, b = rgb & 0xFF;
                nichtGras += g > r + 8 && g > b + 8 ? 0 : 1;
            }
        }
        if (nichtGras < 4 * gs * gs) {
            throw new AssertionError("Türen bei 2 px nicht zu sehen: " + nichtGras + " Pixel ausser Gras");
        }
        if (!AUSGABE.isEmpty()) {
            try {
                ImageIO.write(nebeneinander(0, teile), "png", Path.of(AUSGABE, "tueren.png").toFile());
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        server.runCommand("tp @a 0.5 -30 0.5 0 90");
    }

    /**
     * Weit heraus: bei 1/2 die Chunks des Clients, ab 1/4 die Kacheln der eigenen Karte, die {@link #selbst} gezeichnet hat,
     * bis 1/32; ohne Satz bei 1/4 die geladenen Chunks. Geprüft wird rechts neben der Marke des Spielers, die die Mitte deckt:
     * Dort liegt die Szene, nicht der dunkle Grund. Bei 1/32 ist der gezeichnete Bereich der Testwelt kleiner als die Marke;
     * dort zählt nur der Kachelmodus. Mit -Pbilder nebeneinander als weit.png. Siehe docs/minimap.md, „Weit heraus“.
     */
    private static void weitHeraus(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("tp @a 0.5 -30 0.5 0 90");
        double[] stufen = {1.0 / 2, 1.0 / 4, 1.0 / 8, 1.0 / 32};
        BufferedImage[] teile = new BufferedImage[stufen.length + 1];
        try {
            for (int i = 0; i < stufen.length; i++) {
                double zoom = stufen[i];
                context.runOnClient(mc -> Minimap.INSTANZ.setzeZoom(zoom));
                context.waitTicks(20);
                if (zoom > Minimap.KACHELN_AB) {
                    context.waitFor(mc -> Minimap.INSTANZ.fertig(), 1200);
                }
                boolean kacheln = context.computeOnClient(mc -> Minimap.INSTANZ.kachelmodus());
                if (kacheln != (zoom <= Minimap.KACHELN_AB)) {
                    throw new AssertionError("Weit heraus bei " + zoom + ": Kachelmodus " + kacheln);
                }
                teile[i] = mitRand(context, context.takeScreenshot(TestScreenshotOptions.of("weit-" + i).disableCounterPrefix()));
                int breite = nebenDemSpieler(context, teile[i]);
                if (zoom > 1.0 / 32 && breite < 4) {
                    throw new AssertionError("Weit heraus bei " + zoom + ": neben dem Spieler nur " + breite + " Pixel Karte");
                }
            }
            // Ohne Satz: Der Baum der eigenen Karte geht weg, nach höchstens 2 s sucht die Minimap neu und zeigt bei 1/4 die Chunks.
            context.runOnClient(mc -> {
                try {
                    Laden.loesche(Downloads.weltOrdner().resolve(Selbst.baum("minecraft:overworld")));
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
                Minimap.INSTANZ.setzeZoom(1.0 / 4);
            });
            context.waitFor(mc -> !Minimap.INSTANZ.kachelmodus(), 200);
            context.waitFor(mc -> Minimap.INSTANZ.fertig(), 1200);
            context.waitTicks(2);
            BufferedImage ohne = mitRand(context, context.takeScreenshot(TestScreenshotOptions.of("weit-ohne").disableCounterPrefix()));
            teile[stufen.length] = ohne;
            int breite = nebenDemSpieler(context, ohne);
            int ecke = ohne.getRGB(ohne.getWidth() / 8, ohne.getHeight() / 8);
            if (breite < 4 || (ecke >> 16 & 0xFF) + (ecke >> 8 & 0xFF) + (ecke & 0xFF) > 60) {
                throw new AssertionError("Weit heraus ohne Satz bei 1/4: neben dem Spieler " + breite + " Pixel Karte, Ecke " + Integer.toHexString(ecke));
            }
            if (!AUSGABE.isEmpty()) {
                ImageIO.write(nebeneinander(0, teile), "png", Path.of(AUSGABE, "weit.png").toFile());
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            context.runOnClient(mc -> Minimap.INSTANZ.setzeZoom(2));
        }
    }

    /**
     * Wie viele Pixel rechts neben der Marke des Spielers, auf der Höhe der Mitte, nicht fast schwarz sind, bis zum ersten
     * dunklen; die Marke deckt die Mitte und zählt nicht.
     */
    private static int nebenDemSpieler(ClientGameTestContext context, BufferedImage bild) {
        int ab = context.computeOnClient(mc -> (int) Math.ceil(Minimap.kopf(Minimap.INSTANZ.zuletzt().seite()) / 2 * mc.getWindow().getGuiScale())) + 2;
        int y = bild.getHeight() / 2, n = 0;
        for (int x = bild.getWidth() / 2 + ab; x < bild.getWidth(); x++, n++) {
            int c = bild.getRGB(x, y);
            if ((c >> 16 & 0xFF) + (c >> 8 & 0xFF) + (c & 0xFF) <= 60) {
                break;
            }
        }
        return n;
    }

    /** Die Reihe der Pflanzen bei z = 20, je zwei Blöcke auseinander; dazu Wasser für den Ackerboden und die Wand der Leiter. */
    private static final String[] PFLANZEN = {
        "setblock -40 -60 20 poppy",
        "setblock -38 -61 20 farmland[moisture=7]", "setblock -38 -60 20 wheat[age=7]", "setblock -38 -61 22 water",
        "setblock -36 -61 20 seagrass",
        "setblock -34 -60 20 pink_petals[facing=north,flower_amount=1]",
        "setblock -32 -60 21 stone", "setblock -32 -60 20 ladder[facing=north]",
        "setblock -30 -60 20 bamboo[age=0,leaves=large]",
    };

    /**
     * Das Testpaket unter /pakete/pflanzen, eigene Modelle nach dem Muster mancher Pakete: eine ersetzte Vorlage
     * {@code block/crop} mit gekippten Flächen, reifer Weizen als zwei Blöcke hohes Modell ohne {@code parent}, die Datei
     * {@code potatoes_stage3} des Spiels mit diesem Modell als {@code parent}, Gras, das neben dem Modell des Spiels ein
     * schräges Kreuz ohne {@code parent} wählt, ein kleiner roter Löwenzahn, eine Fläche halb so breit und hoch wie der
     * Block, ein Lauch aus zwei solchen Flächen hintereinander, im Modell zuerst die blaue hinten im Norden, dann die rote
     * vorn, und als Rübe ein hoher Weizen: Flächen 32 hoch, in der Textur 32 × 32 nur das Viertel links unten deckend, die
     * obere Hälfte des Modells also durchsichtig. Siehe docs/minimap.md, „Pflanzen aus Paketen“.
     */
    private static final String[] PAKET_PFLANZEN = {
        "pack.mcmeta",
        "assets/minecraft/blockstates/short_grass.json",
        "assets/minecraft/blockstates/wheat.json",
        "assets/minecraft/blockstates/allium.json",
        "assets/minecraft/blockstates/beetroots.json",
        "assets/minecraft/blockstates/cobweb.json",
        "assets/minecraft/blockstates/dandelion.json",
        "assets/minecraft/models/block/crop.json",
        "assets/minecraft/models/block/heroicmap_test_gras.json",
        "assets/minecraft/models/block/heroicmap_test_hoher_weizen.json",
        "assets/minecraft/models/block/heroicmap_test_hohes_getreide.json",
        "assets/minecraft/models/block/heroicmap_test_klein.json",
        "assets/minecraft/models/block/heroicmap_test_liegend.json",
        "assets/minecraft/models/block/heroicmap_test_schraeges_kreuz.json",
        "assets/minecraft/models/block/heroicmap_test_vorn_hinten.json",
        "assets/minecraft/models/block/heroicmap_test_weizen_reif.json",
        "assets/minecraft/models/block/potatoes_stage3.json",
        "assets/minecraft/textures/block/heroicmap_test_hoher_weizen.png",
    };

    /**
     * Ein Feld: Weizen jung bis reif, Karotten, Kartoffeln, Gras und Farn, um (-56, 43). Wasser an beiden Enden hält das ganze
     * Ackerland feucht; ein Zufallstick liesse es sonst trocknen, und trockenes sieht anders aus.
     */
    private static final String[] FELD = {
        "fill -62 -61 38 -48 -61 48 grass_block", "fill -62 -60 38 -48 -50 48 air",
        "fill -60 -61 40 -53 -61 42 farmland[moisture=7]", "setblock -52 -61 41 water", "setblock -61 -61 41 water",
        "setblock -60 -60 40 wheat[age=0]", "setblock -59 -60 40 wheat[age=2]", "setblock -58 -60 40 wheat[age=4]",
        "setblock -57 -60 40 wheat[age=6]", "fill -56 -60 40 -53 -60 40 wheat[age=7]",
        "fill -60 -60 42 -57 -60 42 carrots[age=7]", "fill -56 -60 42 -53 -60 42 potatoes[age=7]",
        "fill -60 -60 44 -53 -60 44 short_grass", "fill -60 -60 46 -57 -60 46 fern", "setblock -54 -60 46 cobweb",
        "setblock -60 -60 45 allium", "setblock -58 -60 41 beetroots[age=3]",
    };

    /**
     * Pflanzen aus Paketen: das Feld bei 4 px und 1 px, Zoom 4, ohne und mit dem Testpaket, mit ihm dazu bei 16 px, Zoom 8.
     * Der kleine Löwenzahn des Pakets steht so verschoben wie sein Block, auch wo sich zwei Blöcke nur in x oder nur in z
     * unterscheiden; siehe docs/minimap.md, „Vorgerechnet je Modell und Versatz“. Mit dem Paket kippen Karotten und
     * Gras ähnlich wie ohne, im Mittel höchstens 45 % anders, und reifer Weizen und Kartoffeln decken das Ackerland,
     * statt wegzufallen; das Spinnennetz des Pakets mit liegender Fläche bleibt, wie es ist; verglichen mit einem Bild derselben Stelle ohne sie, denn Ackerland in verschiedenen Reihen ist
     * verschieden hell. Die Kartoffeln tragen im Testpaket die Textur des reifen Weizens, denn die linke Hälfte ihrer eigenen
     * deckt nur ein Drittel des Blocks. Erst alle Bilder, dann die Prüfung. Siehe docs/minimap.md, „Pflanzen aus Paketen“.
     */
    private static void pflanzenAusPaketen(ClientGameTestContext context, TestServerContext server) {
        for (String befehl : FELD) {
            server.runCommand(befehl);
        }
        int[][] paare = versatzPaare();
        for (int[] p : paare) {
            server.runCommand("setblock " + p[0] + " -60 " + p[1] + " dandelion");
            server.runCommand("setblock " + p[2] + " -60 " + p[3] + " dandelion");
        }
        Path ordner = FabricLoader.getInstance().getGameDir().resolve("resourcepacks").resolve("heroicmap-pflanzen-test");
        try {
            for (String datei : PAKET_PFLANZEN) {
                Path ziel = ordner.resolve(datei);
                Files.createDirectories(ziel.getParent());
                try (InputStream rein = Bilder.class.getResourceAsStream("/pakete/pflanzen/" + datei)) {
                    Files.copy(rein, ziel, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        // Zuerst das Ackerland ohne reifen Weizen und Kartoffeln, an derselben Stelle: Damit vergleicht die Prüfung, ob sie decken.
        context.runOnClient(mc -> {
            Minimap.INSTANZ.setzeScale(4);
            Minimap.INSTANZ.setzeZoom(4);
        });
        server.runCommand("fill -56 -60 40 -53 -60 40 air");
        server.runCommand("fill -56 -60 42 -53 -60 42 air");
        server.runCommand("setblock -54 -60 46 air");
        context.waitTicks(10);
        BufferedImage boden = minimapBei(context, server, -56.5, 43.5, "pakete-4px-boden");
        server.runCommand("fill -56 -60 40 -53 -60 40 wheat[age=7]");
        server.runCommand("fill -56 -60 42 -53 -60 42 potatoes[age=7]");
        server.runCommand("setblock -54 -60 46 cobweb");
        context.waitTicks(10);
        List<BufferedImage> bilder = new ArrayList<>();
        try {
            for (boolean mitPaket : new boolean[] {false, true}) {
                paket(context, "file/heroicmap-pflanzen-test", mitPaket);
                for (int scale : mitPaket ? new int[] {4, 1, 16} : new int[] {4, 1}) {
                    context.runOnClient(mc -> {
                        Minimap.INSTANZ.setzeScale(scale);
                        Minimap.INSTANZ.setzeZoom(scale == 16 ? 8 : 4);
                    });
                    context.waitTicks(10);
                    bilder.add(minimapBei(context, server, -56.5, 43.5, "pakete-" + scale + "px-" + (mitPaket ? "mit" : "ohne")));
                }
            }
        } finally {
            paket(context, "file/heroicmap-pflanzen-test", false);
        }
        if (!AUSGABE.isEmpty()) {
            try {
                ImageIO.write(nebeneinander(0, bilder.toArray(BufferedImage[]::new)), "png", Path.of(AUSGABE, "pflanzen-pakete.png").toFile());
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        server.runCommand("tp @a 0.5 -30 0.5 0 90");
        BufferedImage ohne = bilder.get(0), mit = bilder.get(2);
        int block = 4 * context.computeOnClient(mc -> mc.getWindow().getGuiScale());
        List<String> fehler = new ArrayList<>();
        // Ähnlich wie ohne Paket, im Mittel: Karotten (z 42) und Gras (z 44) kippen, die schon gekippten Flächen des Pakets weiter.
        // Zählten bei Pflanzen alle Flächen nach oben, stünden sie als Streifen da, im Mittel rund doppelt so anders.
        double summe = 0;
        for (int[] b : new int[][] {{-60, 42}, {-59, 42}, {-58, 42}, {-57, 42}, {-60, 44}, {-58, 44}, {-56, 44}, {-54, 44}}) {
            double anders = anteilAnders(mit, b[0], b[1], ohne, b[0], b[1], block);
            LOGGER.info("Pflanzen aus Paketen ({}, {}) anders als ohne Paket: {}", b[0], b[1], anders);
            summe += anders;
        }
        if (summe / 8 > 0.45) {
            fehler.add("Karotten und Gras im Mittel zu " + Math.round(100 * summe / 8) + " % anders als ohne Paket, statt höchstens 45 %");
        }
        // Getönt: Farn (z 46) ohne Paket in der Farbe des Bioms, kaum ein grauer Pixel; ohne Licht und Tönung stünde er grau wie
        // seine Textur.
        double grau = 0;
        for (int x = -60; x <= -57; x++) {
            grau += anteilGrau(ohne, x, 46, block) / 4;
        }
        LOGGER.info("Pflanzen aus Paketen, Farn ohne Paket grau: {}", grau);
        if (grau > 0.1) {
            fehler.add("Farn zu " + Math.round(100 * grau) + " % grau statt höchstens 10 %");
        }
        // Deckt das Ackerland: reifer Weizen (z 40) und Kartoffeln (z 42), verglichen mit derselben Stelle ohne sie.
        for (int[] b : new int[][] {{-56, 40}, {-55, 40}, {-54, 40}, {-53, 40}, {-56, 42}, {-55, 42}, {-54, 42}, {-53, 42}}) {
            double wieBoden = 1 - anteilAnders(mit, b[0], b[1], boden, b[0], b[1], block);
            if (wieBoden > 0.5) {
                fehler.add("(" + b[0] + ", " + b[1] + ") zu " + Math.round(100 * wieBoden) + " % wie das Ackerland ohne Pflanze");
            }
        }
        // Ein Modell mit liegender Fläche bleibt, wie es ist: das Spinnennetz des Pakets, ohne Versatz des Blocks, mit einer flachen
        // Fläche im Westen und einer stehenden über den ganzen Block. Im Westen die Fläche, im Osten der Boden; kippte die stehende
        // Fläche, deckte sie ihn.
        double west = anteilAndersHaelfte(mit, boden, -54, 46, block, false), ost = anteilAndersHaelfte(mit, boden, -54, 46, block, true);
        LOGGER.info("Pflanzen aus Paketen, Spinnennetz mit liegender Fläche: Westen anders {}, Osten anders {}", west, ost);
        if (west < 0.5 || ost > 0.1) {
            fehler.add("Spinnennetz mit liegender Fläche im Westen zu " + Math.round(100 * west) + " % anders als der Boden (mindestens 50 %), im Osten zu "
                    + Math.round(100 * ost) + " % (höchstens 10 %)");
        }
        // Der kleine Löwenzahn bei 16 px, je Paar: um den Versatz seiner Blöcke verschoben, in x wie sie, in z um √½ davon, denn
        // er kippt mit. Teilten zwei Blöcke mit anderem Versatz eine Draufsicht, stünde er in beiden gleich.
        for (int[] p : paare) {
            double[] a = rotMitte(bilder.get(4), p[0], p[1], 2 * block), b = rotMitte(bilder.get(4), p[2], p[3], 2 * block);
            net.minecraft.world.phys.Vec3 va = versatz(p[0], p[1]), vb = versatz(p[2], p[3]);
            double erwartetX = vb.x - va.x, erwartetZ = (vb.z - va.z) * Math.sqrt(0.5), dx = b[0] - a[0], dz = b[1] - a[1];
            LOGGER.info("Pflanzen aus Paketen, Löwenzahn ({}, {}) gegen ({}, {}): verschoben x {}, z {}, erwartet x {}, z {}", p[0], p[1],
                    p[2], p[3], dx, dz, erwartetX, erwartetZ);
            if (!(Math.abs(dx - erwartetX) <= 0.1 && Math.abs(dz - erwartetZ) <= 0.1)) {
                fehler.add("Löwenzahn (" + p[2] + ", " + p[3] + ") gegen (" + p[0] + ", " + p[1] + ") um x " + dx + ", z " + dz
                        + " Block verschoben statt x " + erwartetX + ", z " + erwartetZ + " (± 0,1)");
            }
        }
        // Der Lauch des Pakets bei 16 px: Die rote Fläche vorn liegt gekippt höher und deckt die blaue, wo beide liegen; blau
        // bleibt nur der Streifen im Norden, rund ein Drittel. Andersherum wäre es rund zwei Drittel.
        int[] farben = farbenImBlock(bilder.get(4), -60, 45, 2 * block);
        double blau = farben[1] / (double) (farben[0] + farben[1]);
        LOGGER.info("Pflanzen aus Paketen, Lauch vorn und hinten: rot {}, blau {}, Anteil blau {}", farben[0], farben[1], blau);
        if (!(blau <= 0.5)) {
            fehler.add("Lauch zu " + Math.round(100 * blau) + " % blau statt höchstens 50 %, rot " + farben[0] + ", blau " + farben[1]);
        }
        double weizenNord = anteilGelb(bilder.get(4), -58, 41, 2 * block, false), weizenSued = anteilGelb(bilder.get(4), -58, 41, 2 * block, true);
        LOGGER.info("Pflanzen aus Paketen, hoher Weizen bei 16 px gelb: Nordhälfte {}, Südhälfte {}", weizenNord, weizenSued);
        // Der ganze Block ist Weizen, nicht nur der Süden: Zählte die leere obere Hälfte beim Einpassen mit, lag er gestaucht
        // im Süden, Nordhälfte 0,125. Siehe docs/minimap.md, „Zuschneiden“.
        if (!(weizenNord >= 0.3 && weizenSued >= 0.3)) {
            fehler.add("hoher Weizen bei 16 px in der Nordhälfte zu " + Math.round(100 * weizenNord) + " %, in der Südhälfte zu "
                    + Math.round(100 * weizenSued) + " % gelb statt je mindestens 30 %");
        }
        if (!fehler.isEmpty()) {
            throw new AssertionError("Pflanzen aus Paketen: " + String.join("; ", fehler));
        }
    }

    /** Wie viele Pixel im Block (x, z) rot sind und wie viele blau, {rot, blau}; Mitte wie bei {@link #rotMitte}. */
    private static int[] farbenImBlock(BufferedImage bild, int x, int z, int block) {
        int ax = bild.getWidth() / 2 + Math.round((x + 56.5f) * block), az = bild.getHeight() / 2 + Math.round((z - 43.5f) * block);
        int[] n = new int[2];
        for (int dy = 0; dy < block; dy++) {
            for (int dx = 0; dx < block; dx++) {
                int c = bild.getRGB(ax + dx, az + dy), r = c >> 16 & 0xFF, g = c >> 8 & 0xFF, b = c & 0xFF;
                n[0] += r > g + 60 ? 1 : 0;
                n[1] += b > r + 60 && b > g + 60 ? 1 : 0;
            }
        }
        return n;
    }

    /** Welcher Anteil der Pixel in der Nord- oder Südhälfte des Blocks (x, z) gelb ist; Mitte wie bei {@link #rotMitte}. */
    private static double anteilGelb(BufferedImage bild, int x, int z, int block, boolean sued) {
        int ax = bild.getWidth() / 2 + Math.round((x + 56.5f) * block), az = bild.getHeight() / 2 + Math.round((z - 43.5f) * block);
        int gelb = 0, alle = 0;
        for (int dy = sued ? block / 2 : 0; dy < (sued ? block : block / 2); dy++) {
            for (int dx = 0; dx < block; dx++) {
                int c = bild.getRGB(ax + dx, az + dy), r = c >> 16 & 0xFF, g = c >> 8 & 0xFF, b = c & 0xFF;
                gelb += r > 150 && g > 120 && b < 90 && r - b > 100 ? 1 : 0;
                alle++;
            }
        }
        return gelb / (double) alle;
    }

    /** Der Versatz des Löwenzahns im Block (x, -60, z). */
    private static net.minecraft.world.phys.Vec3 versatz(int x, int z) {
        return net.minecraft.world.level.block.Blocks.DANDELION.defaultBlockState().getOffset(new net.minecraft.core.BlockPos(x, -60, z));
    }

    /**
     * Zwei Paare Blöcke am Rand des Felds, je {x1, z1, x2, z2}: das erste mit gleichem Versatz in x und in z um mindestens 8/30
     * Block verschieden, das zweite umgekehrt.
     */
    private static int[][] versatzPaare() {
        List<int[]> plaetze = new ArrayList<>();
        for (int z : new int[] {38, 39, 47, 48}) {
            for (int x = -62; x <= -51; x++) {
                plaetze.add(new int[] {x, z});
            }
        }
        int[] nurZ = null, nurX = null;
        for (int i = 0; i < plaetze.size(); i++) {
            for (int j = i + 1; j < plaetze.size(); j++) {
                int[] a = plaetze.get(i), b = plaetze.get(j);
                net.minecraft.world.phys.Vec3 va = versatz(a[0], a[1]), vb = versatz(b[0], b[1]);
                if (nurZ == null && va.x == vb.x && Math.abs(va.z - vb.z) >= 0.26) {
                    nurZ = new int[] {a[0], a[1], b[0], b[1]};
                }
                if (nurX == null && va.z == vb.z && Math.abs(va.x - vb.x) >= 0.26) {
                    nurX = new int[] {a[0], a[1], b[0], b[1]};
                }
            }
        }
        if (nurZ == null || nurX == null) {
            throw new AssertionError("Kein Paar Blöcke, deren Versatz sich nur in z oder nur in x unterscheidet");
        }
        return new int[][] {nurZ, nurX};
    }

    /**
     * Die Mitte der roten Pixel im Block (x, z), in Blöcken ab seiner Nordwestecke; NaN ohne rote. Die Minimap steht mit dem
     * Spieler bei (-56,5, 43,5) in der Mitte, {@code block} Pixel je Block.
     */
    private static double[] rotMitte(BufferedImage bild, int x, int z, int block) {
        int ax = bild.getWidth() / 2 + Math.round((x + 56.5f) * block), az = bild.getHeight() / 2 + Math.round((z - 43.5f) * block);
        double sx = 0, sz = 0;
        int n = 0;
        for (int dy = 0; dy < block; dy++) {
            for (int dx = 0; dx < block; dx++) {
                int c = bild.getRGB(ax + dx, az + dy);
                if ((c >> 16 & 0xFF) > (c >> 8 & 0xFF) + 60) {
                    sx += dx + 0.5;
                    sz += dy + 0.5;
                    n++;
                }
            }
        }
        return new double[] {sx / n / block, sz / n / block};
    }

    /** Welcher Anteil der Pixel im Inneren des Blocks (x, z) grau ist, die Kanäle höchstens 12 auseinander; Mitte wie dort. */
    private static double anteilGrau(BufferedImage a, int x, int z, int block) {
        int ax = a.getWidth() / 2 + Math.round((x + 56.5f) * block), az = a.getHeight() / 2 + Math.round((z - 43.5f) * block);
        int grau = 0, alle = 0;
        for (int dy = 1; dy < block - 1; dy++) {
            for (int dx = 1; dx < block - 1; dx++) {
                int p = a.getRGB(ax + dx, az + dy), r = p >> 16 & 0xFF, g = p >> 8 & 0xFF, b = p & 0xFF;
                grau += Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)) <= 12 ? 1 : 0;
                alle++;
            }
        }
        return grau / (double) alle;
    }

    /** Wie {@link #anteilAnders}, nur in der West- oder Osthälfte des Blocks (x, z), gegen dieselbe Stelle in {@code b}. */
    private static double anteilAndersHaelfte(BufferedImage a, BufferedImage b, int x, int z, int block, boolean ost) {
        int ax = a.getWidth() / 2 + Math.round((x + 56.5f) * block), az = a.getHeight() / 2 + Math.round((z - 43.5f) * block);
        int anders = 0, alle = 0;
        for (int dy = 1; dy < block - 1; dy++) {
            for (int dx = ost ? block / 2 : 1; dx < (ost ? block - 1 : block / 2); dx++) {
                int p = a.getRGB(ax + dx, az + dy), q = b.getRGB(ax + dx, az + dy);
                boolean gleich = true;
                for (int s = 0; s <= 16; s += 8) {
                    gleich &= Math.abs((p >> s & 0xFF) - (q >> s & 0xFF)) <= 4;
                }
                anders += gleich ? 0 : 1;
                alle++;
            }
        }
        return anders / (double) alle;
    }

    /**
     * Welcher Anteil der Pixel im Inneren des Blocks (x, z) in {@code a} mehr als 4 in einem Kanal von denen des Blocks (x2, z2)
     * in {@code b} abweicht; die Minimap steht mit dem Spieler bei (-56,5, 43,5) in der Mitte, {@code block} Pixel je Block.
     */
    private static double anteilAnders(BufferedImage a, int x, int z, BufferedImage b, int x2, int z2, int block) {
        int ax = a.getWidth() / 2 + Math.round((x + 56.5f) * block), az = a.getHeight() / 2 + Math.round((z - 43.5f) * block);
        int bx = b.getWidth() / 2 + Math.round((x2 + 56.5f) * block), bz = b.getHeight() / 2 + Math.round((z2 - 43.5f) * block);
        int anders = 0, alle = 0;
        for (int dy = 1; dy < block - 1; dy++) {
            for (int dx = 1; dx < block - 1; dx++) {
                int p = a.getRGB(ax + dx, az + dy), q = b.getRGB(bx + dx, bz + dy);
                boolean gleich = true;
                for (int s = 0; s <= 16; s += 8) {
                    gleich &= Math.abs((p >> s & 0xFF) - (q >> s & 0xFF)) <= 4;
                }
                anders += gleich ? 0 : 1;
                alle++;
            }
        }
        return anders / (double) alle;
    }

    /** Schaltet das Paket {@code id} an oder aus und lädt die Ressourcen neu, wie das Menü der Pakete. */
    private static void paket(ClientGameTestContext context, String id, boolean an) {
        java.util.concurrent.CompletableFuture<Void> fertig = context.computeOnClient(mc -> {
            net.minecraft.server.packs.repository.PackRepository r = mc.getResourcePackRepository();
            r.reload();
            List<String> gewaehlt = new ArrayList<>(r.getSelectedIds());
            gewaehlt.remove(id);
            if (an) {
                gewaehlt.add(id);
            }
            r.setSelected(gewaehlt);
            return mc.reloadResourcePacks();
        });
        // Fertig erst, wenn auch das Bild des Ladens ausgeblendet ist.
        context.waitFor(mc -> fertig.isDone() && mc.gui.overlay() == null, 1200);
        context.waitTicks(5);
    }

    /**
     * Mit den Assets des Spiels schneidet das Zuschneiden vor dem Kippen nichts: Jede Fläche jeder Bodenpflanze, die kippt,
     * bleibt, wie sie ist, je Zustand über vier Varianten. So bleiben Feld, Wiese und Seegras bitgleich. Siehe docs/minimap.md,
     * „Zuschneiden“.
     */
    private static void pflanzenDesSpielsBleiben(ClientGameTestContext context) {
        int[] zahl = context.computeOnClient(mc -> {
            int flaechen = 0, geschnitten = 0;
            Map<net.minecraft.client.renderer.texture.TextureAtlasSprite, ChunkMaler.Texel> texel = new java.util.IdentityHashMap<>();
            var modelle = mc.getModelManager().getBlockStateModelSet();
            for (net.minecraft.world.level.block.Block block : net.minecraft.core.registries.BuiltInRegistries.BLOCK) {
                for (var state : block.getStateDefinition().getPossibleStates()) {
                    if (!Pflanzen.bodenpflanze(state)) {
                        continue;
                    }
                    for (int variante = 0; variante < 4; variante++) {
                        List<net.minecraft.client.renderer.block.dispatch.BlockStateModelPart> teile = new ArrayList<>();
                        modelle.get(state).collectParts(net.minecraft.util.RandomSource.create(variante), teile);
                        for (var teil : teile) {
                            List<net.minecraft.client.resources.model.geometry.BakedQuad> quads = new ArrayList<>(teil.getQuads(null));
                            for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
                                quads.addAll(teil.getQuads(d));
                            }
                            for (var q : quads) {
                                if (ChunkMaler.liegt(q)) {
                                    continue;
                                }
                                float[] e = new float[12], uv = new float[8];
                                for (int k = 0; k < 4; k++) {
                                    e[3 * k] = q.position(k).x();
                                    e[3 * k + 1] = q.position(k).y();
                                    e[3 * k + 2] = q.position(k).z();
                                    uv[2 * k] = net.minecraft.client.model.geom.builders.UVPair.unpackU(q.packedUV(k));
                                    uv[2 * k + 1] = net.minecraft.client.model.geom.builders.UVPair.unpackV(q.packedUV(k));
                                }
                                float[] e0 = e.clone(), uv0 = uv.clone();
                                var s = q.materialInfo().sprite();
                                ChunkMaler.zuschneiden(e, 0, uv, 0, texel.computeIfAbsent(s, ChunkMaler.Texel::von), s.getU0(),
                                        s.getU1() - s.getU0(), s.getV0(), s.getV1() - s.getV0());
                                flaechen++;
                                geschnitten += Arrays.equals(e, e0) && Arrays.equals(uv, uv0) ? 0 : 1;
                            }
                        }
                    }
                }
            }
            return new int[] {flaechen, geschnitten};
        });
        LOGGER.info("Pflanzen des Spiels: {} Flächen, die kippen, davon zugeschnitten {}", zahl[0], zahl[1]);
        if (zahl[0] < 1000 || zahl[1] != 0) {
            throw new AssertionError("Pflanzen des Spiels: " + zahl[1] + " von " + zahl[0] + " Flächen zugeschnitten statt 0 (mindestens 1000 geprüft)");
        }
    }

    /**
     * Was „Relief“ an der Säule gegen „Flach“ ändert, Spalten 59 bis 63 in x und z, Norden oben: + heller, - dunkler, . gleich.
     * Nur die Spalten am Rand der Säule; in den Ecken nach Nordosten und Südwesten hebt es sich auf.
     */
    private static final String[] KANTEN = {".....", ".++..", ".+.-.", "..--.", "....."};

    /**
     * Relief auf der Minimap nah: eine Säule, 13 Blöcke hoch, bei 4 px mit Flach, Relief und Relief + Schatten. Relief hellt
     * ihre Kanten nach Westen und Norden auf und dunkelt die nach Osten und Süden ab, Relief + Schatten dunkelt dazu die 45
     * Spalten in ihrem Schatten südöstlich ab. Dann mit Relief + Schatten ein Turm im Chunk nordwestlich: Sein Schatten fällt
     * in den Chunk der Säule, den nur der Ring neu malt. Verglichen wird je Spalte auf der Karte, siehe docs/entwicklung.md,
     * „Bilder der Minimap vergleichen“, und docs/minimap.md, „Relief“.
     */
    private static void reliefNah(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("fill 60 -60 60 62 -48 62 stone");
        // Erst die Chunks im Bild, 2 bis 4 in x und z: Dem ersten Bild fehlte sonst, was noch lädt.
        server.runCommand("tp @a 61.5 -30 58.5 0 90");
        context.waitFor(mc -> {
            for (int c = 0; c < 9; c++) {
                if (mc.level == null || mc.level.getChunkSource().getChunk(2 + c % 3, 2 + c / 3, ChunkStatus.FULL, false) == null) {
                    return false;
                }
            }
            return true;
        }, 600);
        context.waitTicks(5);
        Relief.Art vorher = context.computeOnClient(mc -> Minimap.INSTANZ.relief());
        context.runOnClient(mc -> {
            Minimap.INSTANZ.setzeScale(4);
            Minimap.INSTANZ.setzeZoom(4);
        });
        Relief.Art[] arten = {Relief.Art.OHNE, Relief.Art.SLOPE, Relief.Art.SHADOWS};
        BufferedImage[] bilder = new BufferedImage[arten.length];
        BufferedImage turm;
        try {
            for (int i = 0; i < arten.length; i++) {
                Relief.Art art = arten[i];
                context.runOnClient(mc -> Minimap.INSTANZ.setzeRelief(art));
                bilder[i] = minimapBei(context, server, 61.5, 58.5, "relief-nah-" + art.name);
            }
            // Der Turm in Chunk (2, 2), nicht an dessen Rand: Ohne Ring malte nur dieser Chunk neu, nicht (3, 3) mit dem Schatten.
            server.runCommand("fill 44 -60 44 45 -41 45 stone");
            context.waitTicks(5);
            turm = minimapBei(context, server, 61.5, 58.5, "relief-nah-turm");
        } finally {
            context.runOnClient(mc -> Minimap.INSTANZ.setzeRelief(vorher));
            server.runCommand("fill 60 -60 60 62 -48 62 air");
            server.runCommand("fill 44 -60 44 45 -41 45 air");
        }
        int block = 4 * context.computeOnClient(mc -> mc.getWindow().getGuiScale()), voll = block * block;
        List<String> kanten = new ArrayList<>();
        for (int z = 59; z <= 63; z++) {
            for (int x = 59; x <= 63; x++) {
                BufferedImage flach = spalten(bilder[0], block, x, z, 1, 1), relief = spalten(bilder[1], block, x, z, 1, 1);
                char soll = KANTEN[z - 59].charAt(x - 59);
                int heller = heller(flach, relief), dunkler = heller(relief, flach);
                if (heller != (soll == '+' ? voll : 0) || dunkler != (soll == '-' ? voll : 0)) {
                    kanten.add("(" + x + ", " + z + ") soll " + soll + ": " + heller + " heller, " + dunkler + " dunkler");
                }
            }
        }
        // Die Säule ist 13 hoch: Ihr Schatten reicht 9 Blöcke diagonal nach Südosten, über 45 Spalten am Boden.
        int schatten = heller(spalten(bilder[2], block, 59, 59, 14, 14), spalten(bilder[1], block, 59, 59, 14, 14));
        int aufgehellt = heller(spalten(bilder[1], block, 59, 59, 14, 14), spalten(bilder[2], block, 59, 59, 14, 14));
        // Im Chunk (3, 3), x und z 48 bis 59, westlich der Säule.
        int ring = heller(spalten(turm, block, 48, 48, 12, 10), spalten(bilder[2], block, 48, 48, 12, 10));
        LOGGER.info("Relief auf der Minimap nah: Spalten der Säule falsch {}; im Schatten {} Pixel dunkler, {} heller; Schatten des Turms {}",
                kanten, schatten, aufgehellt, ring);
        if (!kanten.isEmpty() || schatten != 45 * voll || aufgehellt != 0 || ring < 20) {
            throw new AssertionError("Relief auf der Minimap nah: Relief gegen Flach an der Säule falsch " + kanten + " (voll " + voll
                    + "); Relief + Schatten gegen Relief " + schatten + " Pixel dunkler statt " + 45 * voll + ", " + aufgehellt
                    + " heller statt 0; Schatten des Turms im Chunk der Säule " + ring + ", mindestens 20");
        }
    }

    /** Aus einem Bild von {@link #minimapBei} bei (61,5, 58,5) und 4 px die Spalten ab (x, z), {@code b} breit und {@code h} hoch. */
    private static BufferedImage spalten(BufferedImage bild, int block, int x, int z, int b, int h) {
        return bild.getSubimage(bild.getWidth() / 2 + Math.round((x - 61.5f) * block), bild.getHeight() / 2 + Math.round((z - 58.5f) * block),
                b * block, h * block);
    }

    /** Wie viele Pixel in {@code b} in einem Kanal um mehr als 2 heller sind als in {@code a}; beide gleich gross. */
    private static int heller(BufferedImage a, BufferedImage b) {
        int n = 0;
        for (int y = 0; y < a.getHeight(); y++) {
            for (int x = 0; x < a.getWidth(); x++) {
                int p = a.getRGB(x, y), q = b.getRGB(x, y);
                boolean heller = false;
                for (int k = 0; k <= 16; k += 8) {
                    heller |= (q >> k & 0xFF) - (p >> k & 0xFF) > 2;
                }
                n += heller ? 1 : 0;
            }
        }
        return n;
    }

    /** Was an ihrer Stelle steht, wenn die Pflanzen weg sind. */
    private static final String[] OHNE_PFLANZEN = {
        "setblock -40 -60 20 air", "setblock -38 -60 20 air", "setblock -36 -61 20 water", "setblock -34 -60 20 air",
        "setblock -32 -60 20 air", "setblock -30 -60 20 bamboo[age=0,leaves=none]",
    };

    /**
     * Pflanzen von oben, bei 4 px und Zoom 4 und nah bei 16 px und Zoom 8, verglichen mit derselben Stelle ohne sie: Mohn,
     * Weizen und Seegras kippen 45° nach Norden, der Weizen eingepasst, das Seegras unter dem Wasser; Bambus kippt seine
     * Blätter; der Blütenteppich mit einer Blüte im Nordwesten hat eine Oberseite und bleibt, ausserhalb der Blüte Gras; die
     * Leiter erbt von keiner Vorlage und fehlt wie bisher. Siehe docs/minimap.md, „Pflanzen von oben“.
     */
    private static void pflanzen(ClientGameTestContext context, TestServerContext server) {
        for (String befehl : PFLANZEN) {
            server.runCommand(befehl);
        }
        context.runOnClient(mc -> {
            Minimap.INSTANZ.setzeScale(4);
            Minimap.INSTANZ.setzeZoom(4);
        });
        context.waitTicks(10);
        BufferedImage mit = minimapBei(context, server, -35.5, 26.5, "pflanzen-mit");
        // Dazu nah, 16 px je Block bei Zoom 8, mit und ohne: der Rand des reifen Weizens im Norden.
        context.runOnClient(mc -> {
            Minimap.INSTANZ.setzeScale(16);
            Minimap.INSTANZ.setzeZoom(8);
        });
        context.waitTicks(10);
        BufferedImage mit16 = minimapBei(context, server, -35.5, 26.5, "pflanzen-16px");
        for (String befehl : OHNE_PFLANZEN) {
            server.runCommand(befehl);
        }
        context.waitTicks(10);
        BufferedImage ohne16 = minimapBei(context, server, -35.5, 26.5, "pflanzen-16px-ohne");
        context.runOnClient(mc -> {
            Minimap.INSTANZ.setzeScale(4);
            Minimap.INSTANZ.setzeZoom(4);
        });
        context.waitTicks(10);
        BufferedImage ohne = minimapBei(context, server, -35.5, 26.5, "pflanzen-ohne");
        int gs16 = context.computeOnClient(mc -> mc.getWindow().getGuiScale()), block16 = 8 * gs16;
        int wx = mit16.getWidth() / 2 + Math.round((-38 + 35.5f) * block16), wz = mit16.getHeight() / 2 - Math.round(6.5f * block16);
        // Der Mohn bei 16 px: seine rote Blüte.
        int px = mit16.getWidth() / 2 + Math.round((-40 + 35.5f) * block16), rot16 = 0;
        for (int y = wz; y < wz + block16; y++) {
            for (int x = px; x < px + block16; x++) {
                int a = mit16.getRGB(x, y);
                rot16 += (a >> 16 & 0xFF) > (a >> 8 & 0xFF) + 60 ? 1 : 0;
            }
        }
        double[] reihen = new double[16];
        for (int r = 0; r < 16; r++) {
            int anders16 = 0, alle16 = 0;
            for (int y = wz + r * block16 / 16; y < wz + (r + 1) * block16 / 16; y++) {
                for (int x = wx; x < wx + block16; x++) {
                    int a = mit16.getRGB(x, y), b = ohne16.getRGB(x, y);
                    boolean gleich = true;
                    for (int sh = 0; sh <= 16; sh += 8) {
                        gleich &= Math.abs((a >> sh & 0xFF) - (b >> sh & 0xFF)) <= 4;
                    }
                    anders16 += gleich ? 0 : 1;
                    alle16++;
                }
            }
            reihen[r] = Math.round(100.0 * anders16 / alle16) / 100.0;
        }
        LOGGER.info("Pflanzen 16 px, reifer Weizen je Texelreihe von Norden, Anteil anders: {}; Mohn rot {}", Arrays.toString(reihen), rot16);
        int gs = context.computeOnClient(mc -> mc.getWindow().getGuiScale()), block = 4 * gs;
        // Die Ecke des Blocks (x, 20) im Bild; der Spieler steht bei (-35,5, 26,5) in der Mitte, seine Marke deckt die Reihe nicht.
        java.util.function.IntUnaryOperator links = x -> mit.getWidth() / 2 + Math.round((x + 35.5f) * block);
        int oben = mit.getHeight() / 2 - Math.round(6.5f * block);
        int[] anders = new int[6];
        int rot = 0, gruen = 0;
        for (int i = 0; i < 6; i++) {
            int x0 = links.applyAsInt(-40 + 2 * i);
            // Der Block ohne den Rand; beim Blütenteppich ohne das Viertel im Nordwesten, wo die Blüte liegt.
            for (int y = oben + 1; y < oben + block - 1; y++) {
                for (int x = x0 + 1; x < x0 + block - 1; x++) {
                    if (i == 3 && x < x0 + block / 2 && y < oben + block / 2) {
                        continue;
                    }
                    int a = mit.getRGB(x, y), b = ohne.getRGB(x, y);
                    boolean gleich = true;
                    for (int s = 0; s <= 16; s += 8) {
                        gleich &= Math.abs((a >> s & 0xFF) - (b >> s & 0xFF)) <= 2;
                    }
                    anders[i] += gleich ? 0 : 1;
                    rot += i == 0 && (a >> 16 & 0xFF) > (a >> 8 & 0xFF) + 60 ? 1 : 0;
                    // Seegras ohne die Tönung des Wassers: grüner als blau.
                    gruen += i == 2 && (a >> 8 & 0xFF) > (a & 0xFF) + 20 ? 1 : 0;
                }
            }
        }
        LOGGER.info("Pflanzen 4 px, anders als ohne: Mohn {} (rot {}), Weizen {}, Seegras {} (grün {}), Blütenteppich {}, Leiter {}, Bambus {}",
                anders[0], rot, anders[1], anders[2], gruen, anders[3], anders[4], anders[5]);
        // Bei 4 px deckt ein Pixel 4 × 4 Texel, ausgeschnitten: Mohn und Seegras sind spärlich, nur einzelne Pixel decken.
        // Gekippt zeigt der Mohn bei 4 px kein Rot mehr; das prüft der Blick bei 16 px. Eingepasst endet der Weizen im Norden in
        // seinen Ähren und reicht bis an den Süden; ohne Einpassen stünde im Norden eine gerade Linie und der Süden bliebe leer.
        // Siehe docs/minimap.md, „Pflanzen von oben“.
        int innen = (block - 2) * (block - 2);
        double sueden = Math.min(Math.min(reihen[12], reihen[13]), Math.min(reihen[14], reihen[15]));
        if (rot16 == 0 || anders[1] < innen / 2 || anders[2] < gs * gs || gruen != 0 || anders[3] != 0 || anders[4] != 0 || anders[5] == 0
                || reihen[0] > 0.3 || sueden < 0.3) {
            throw new AssertionError("Pflanzen von oben: Pixel anders als ohne Pflanze, Mohn " + anders[0] + " (rot bei 16 px " + rot16
                    + "), Weizen " + anders[1] + ", Seegras " + anders[2] + " von " + innen + " (grün ohne Wasser " + gruen
                    + " statt 0); Blütenteppich ausser im Nordwesten " + anders[3] + " und Leiter " + anders[4] + " statt 0; Bambus "
                    + anders[5] + " statt mehr als 0; Weizen bei 16 px im Norden " + reihen[0] + " statt höchstens 0,3, im Süden "
                    + sueden + " statt mindestens 0,3");
        }
        if (!AUSGABE.isEmpty()) {
            try {
                ImageIO.write(nebeneinander(0, mit, ohne), "png", Path.of(AUSGABE, "pflanzen.png").toFile());
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        server.runCommand("tp @a 0.5 -30 0.5 0 90");
    }

    /**
     * Öffnet die Vollbildkarte mit einem kleinen Satz gemalter Testkacheln um den Ursprung,
     * scale 4, Stufen 0 bis 2, und nimmt sie auf der feinsten Stufe auf; dazu ein angehefteter
     * Wegpunkt auf der Karte und einer am Rand. Siehe docs/wegpunkte.md.
     */
    private static void vollbildkarte(ClientGameTestContext context) {
        Path baum = testsatz();
        context.runOnClient(mc -> {
            Wegpunkte.INSTANZ.setze("minecraft:overworld", 20, -12);
            Wegpunkte.INSTANZ.setze("minecraft:overworld", 900, 300);
            Wegpunkte.INSTANZ.umschalten(Wegpunkte.INSTANZ.punkte().getFirst());
            mc.gui.setScreen(new Karte(Satz.lies(baum)));
        });
        context.waitTicks(40);
        Path bild = context.takeScreenshot(TestScreenshotOptions.of("vollbildkarte").disableCounterPrefix());
        // Die Schnellverwaltung mit benannten Wegpunkten, einer Region, einer Linie und einem Todespunkt. Siehe docs/verwaltung.md.
        context.runOnClient(mc -> {
            Wegpunkte w = Wegpunkte.INSTANZ;
            String d = "minecraft:overworld";
            w.benenne(w.punktAuf(d, 20, -12), "Mine");
            w.benenne(w.punktAuf(d, 900, 300), "Hafen");
            w.setzeForm(d, List.of(new Wegpunkte.Ecke(-30, -20, 0), new Wegpunkte.Ecke(-10, -20, 0), new Wegpunkte.Ecke(-10, 0, 0),
                    new Wegpunkte.Ecke(-30, 0, 0)));
            w.benenne(w.eigeneFormen().getLast(), "Hof");
            w.setzeForm(d, List.of(new Wegpunkte.Ecke(0, 10, 0), new Wegpunkte.Ecke(30, 25, 0)));
            w.benenne(w.eigeneFormen().getLast(), "Weg zum Hafen");
            w.setzeTod(d, 5, 5, 16, System.currentTimeMillis());
            mc.gui.setScreen(new Karte(Satz.lies(baum)).mitVerwaltung());
        });
        context.waitTicks(10);
        Path verwaltung = context.takeScreenshot(TestScreenshotOptions.of("verwaltung").disableCounterPrefix());
        if (!AUSGABE.isEmpty()) {
            try {
                Files.copy(bild, Path.of(AUSGABE, "vollbildkarte.png"), StandardCopyOption.REPLACE_EXISTING);
                Files.copy(verwaltung, Path.of(AUSGABE, "verwaltung.png"), StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        context.runOnClient(mc -> {
            mc.gui.setScreen(null);
            Wegpunkte.INSTANZ.leeren();
        });
    }

    /**
     * Die selbst gezeichnete Karte der Szene, in dieser Einzelspielerwelt gewählt wie ein Spieler:
     * Karte ohne Satz, „Karte laden …“, Massstab auf 2 px, „Selbst“, Ja, Zurück; die Karte zeigt dann
     * die eigene auf ihrer feinsten Stufe. Auch wenn die Minimap als beschäftigt gilt, wird um den
     * Spieler alles gezeichnet; dann schreiben und aufnehmen. Siehe docs/selbst.md, „Bild“.
     */
    private static void selbst(ClientGameTestContext context) {
        // Der Ordner der Einzelspielerwelt, wie ihn der Mod nimmt; ohne ihn ginge „Selbst“ nicht (mod#83).
        Path welt = context.computeOnClient(mc -> Downloads.weltOrdner());
        if (welt == null || !welt.getParent().getFileName().toString().startsWith("einzelspieler_")) {
            throw new AssertionError("Ordner der Einzelspielerwelt: " + welt);
        }
        try {
            Laden.loesche(welt.resolve(Selbst.baum("minecraft:overworld")));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        context.runOnClient(mc -> {
            // Die Minimap gilt ab der Wahl als beschäftigt: Die eigene Karte bekommt höchstens einen Chunk je Tick.
            Minimap.INSTANZ.fuerTestBeschaeftigt(true);
            Karte ohne = new Karte(null);
            mc.gui.setScreen(ohne);
            mc.gui.setScreen(new Auswahl(ohne));
        });
        context.waitTicks(2);
        // Der Umschalter des Massstabs mit der Maus, von 4 px weiter auf 1 und auf 2.
        int[] knopf = context.computeOnClient(mc -> mc.gui.screen().children().stream()
                .filter(w -> w instanceof CycleButton<?>).map(w -> (CycleButton<?>) w).findFirst()
                .map(c -> new int[] {c.getX() + c.getWidth() / 2, c.getY() + c.getHeight() / 2, mc.getWindow().getGuiScale()})
                .orElseThrow());
        for (int i = 0; i < 2; i++) {
            context.getInput().setCursorPos(knopf[0] * knopf[2], knopf[1] * knopf[2]);
            context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
            context.waitTick();
        }
        context.clickScreenButton("heroicmap.selbst.knopf");
        context.waitFor(mc -> mc.gui.screen() instanceof ConfirmScreen, 100);
        context.clickScreenButton("gui.yes");
        context.waitTicks(2);
        context.clickScreenButton("gui.back");
        context.waitTicks(2);
        // Die Karte öffnet auf ihrer feinsten Stufe, nicht auf der des Testsatzes davor. Siehe docs/vollbildkarte.md, „Lage merken“.
        String baum = context.computeOnClient(mc -> mc.gui.screen() instanceof Karte k && k.satz() != null
                ? k.satz().ordner().getParent().getFileName().toString() + " " + k.satz().massstab() + " " + k.satz().stufe()
                        + " " + k.stufe()[0] : null);
        if (baum == null || !baum.startsWith(Selbst.PRAEFIX) || !baum.endsWith(" 2 7 7")) {
            throw new AssertionError("Nach „Selbst“ mit 2 px zeigt die Karte " + baum);
        }
        context.runOnClient(mc -> mc.gui.screen().onClose());

        context.waitFor(mc -> Selbst.INSTANZ.fertig(mc.player.chunkPosition(), 2), 1200);
        context.runOnClient(mc -> Minimap.INSTANZ.fuerTestBeschaeftigt(false));
        context.computeOnClient(mc -> Selbst.INSTANZ.schreibeJetzt()).join();
        // Mit 2 px liegt die feinste Stufe auf 7, im Ordner des Massstabs; Stufe 8 gibt es nicht.
        Path ordner = welt.resolve(Selbst.baum("minecraft:overworld")).resolve("2");
        if (!Files.isDirectory(ordner.resolve("7")) || Files.exists(ordner.resolve("8"))) {
            throw new AssertionError("Kacheln mit 2 px nicht bis Stufe 7 unter " + ordner);
        }
        context.runOnClient(mc -> mc.gui.setScreen(new Karte(Satz.fuer(welt, "minecraft:overworld", Zeigt.OHNE))));
        context.waitTicks(40);
        Path bild = context.takeScreenshot(TestScreenshotOptions.of("selbst").disableCounterPrefix());
        // Dieselbe Karte mit Chunklinien, dann die Minimap im HUD mit ihnen. Siehe docs/minimap.md, „Chunklinien“.
        context.runOnClient(mc -> Minimap.INSTANZ.setzeChunklinien(true));
        context.waitTicks(2);
        Path linien = context.takeScreenshot(TestScreenshotOptions.of("chunklinien").disableCounterPrefix());
        // Dünn auf der Kante, bei 1920 × 1080 mit GUI-Massstab 2 und 4; geprüft erst, wenn alle Bilder da sind.
        int[][] spalten = new int[2][], bereiche = new int[2][];
        Path[] karteGs = beiGs24(context, "chunklinien", spalten, bereiche, false);
        context.runOnClient(mc -> {
            mc.gui.screen().onClose();
            Minimap.INSTANZ.setzeZoom(2);
        });
        context.waitFor(mc -> Minimap.INSTANZ.fertig(), 1200);
        context.waitTicks(2);
        Path minimapLinien = context.takeScreenshot(TestScreenshotOptions.of("minimap-chunklinien").disableCounterPrefix());
        schneide(context, minimapLinien, minimapLinien.resolveSibling("minimap-chunklinien-ausschnitt.png"));
        int[][] spaltenMinimap = new int[2][], bereicheMinimap = new int[2][];
        Path[] minimapGs = beiGs24(context, "minimap-chunklinien", spaltenMinimap, bereicheMinimap, true);
        try {
            if (!AUSGABE.isEmpty()) {
                Files.copy(bild, Path.of(AUSGABE, "selbst.png"), StandardCopyOption.REPLACE_EXISTING);
                Files.copy(linien, Path.of(AUSGABE, "chunklinien.png"), StandardCopyOption.REPLACE_EXISTING);
                schneide(context, minimapLinien, Path.of(AUSGABE, "minimap-chunklinien.png"));
            }
            for (int i = 0; i < 2; i++) {
                pruefeDuenn(karteGs[i], spalten[i], bereiche[i], "der Karte bei GUI-Massstab " + (2 + 2 * i));
                pruefeDuenn(minimapGs[i], spaltenMinimap[i], bereicheMinimap[i], "der Minimap bei GUI-Massstab " + (2 + 2 * i));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        context.runOnClient(mc -> {
            Minimap.INSTANZ.setzeChunklinien(false);
            Selbst.INSTANZ.leeren();
        });
    }

    /**
     * Leert den Ordner dieser Einzelspielerwelt unter heroicmap/ und liest die Wegpunkte neu: Der
     * Mod merkt sich dort Wegpunkte, Kartenlage und die eigene Karte, sonst brächte ein früherer Lauf
     * sie mit. Siehe docs/download.md, „Ablage“.
     */
    /** Wie viel der inneren Hälfte der Minimap im Bild gezeichnet ist, nicht fast schwarz wie der leere Grund. */
    private static double gezeichnet(Path bild, Minimap.Rahmen r, int gs) {
        try {
            BufferedImage b = ImageIO.read(bild.toFile());
            int s = r.seite() * gs, x0 = r.x() * gs + s / 4, y0 = r.y() * gs + s / 4;
            long voll = 0, alle = 0;
            for (int y = y0; y < y0 + s / 2; y++) {
                for (int x = x0; x < x0 + s / 2; x++) {
                    int c = b.getRGB(x, y);
                    voll += (c >> 16 & 0xFF) + (c >> 8 & 0xFF) + (c & 0xFF) > 60 ? 1 : 0;
                    alle++;
                }
            }
            return (double) voll / alle;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static void leereWelt(ClientGameTestContext context) {
        context.runOnClient(mc -> {
            Path welt = Downloads.weltOrdner();
            try {
                Laden.loesche(welt);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            Wegpunkte.INSTANZ.lies(welt);
        });
    }

    private static java.util.List<String> liste() throws IOException {
        try (InputStream rein = Bilder.class.getResourceAsStream("/satz/liste.txt")) {
            return new String(rein.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).lines().filter(z -> !z.isBlank()).toList();
        }
    }

    /** Der Ausschnitt der Minimap samt Rand, in Pixeln des Fensters. */
    /**
     * Bei 1920 × 1080 mit GUI-Massstab 2 und 4 je ein Bild {@code name}-gs2 und -gs4, die Minimap auch als Ausschnitt; dazu die
     * Spalten der senkrechten Chunklinien in {@code spalten} und in {@code bereiche} die Fläche, auf der sie geprüft werden, in
     * Pixeln: die Mitte der Vollbildkarte links der Knöpfe oder das Innere der Minimap. Danach das Fenster wie vorher. Siehe
     * docs/minimap.md, „Chunklinien“.
     */
    private static Path[] beiGs24(ClientGameTestContext context, String name, int[][] spalten, int[][] bereiche, boolean minimap) {
        int[] vorher = context.computeOnClient(mc -> new int[] {mc.getWindow().getWidth(), mc.getWindow().getHeight(), mc.options.guiScale().get()});
        Path[] bilder = new Path[2];
        try {
            context.getInput().resizeWindow(1920, 1080);
            for (int i = 0; i < 2; i++) {
                int gs = 2 + 2 * i;
                context.runOnClient(mc -> {
                    mc.options.guiScale().set(gs);
                    mc.resizeGui();
                });
                context.waitTicks(10);
                if (minimap) {
                    context.waitFor(mc -> Minimap.INSTANZ.fertig(), 1200);
                    context.waitTicks(2);
                }
                int echt = context.computeOnClient(mc -> mc.getWindow().getGuiScale());
                if (echt != gs) {
                    throw new AssertionError("GUI-Massstab " + echt + " statt " + gs);
                }
                bilder[i] = context.takeScreenshot(TestScreenshotOptions.of(name + "-gs" + gs).disableCounterPrefix());
                if (minimap) {
                    schneide(context, bilder[i], bilder[i].resolveSibling(name + "-gs" + gs + "-ausschnitt.png"));
                    spalten[i] = context.computeOnClient(mc -> Minimap.INSTANZ.chunklinienSpalten());
                    bereiche[i] = context.computeOnClient(mc -> {
                        Minimap.Rahmen r = Minimap.INSTANZ.rahmen(mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
                        int n = r.seite() * gs;
                        return new int[] {r.x() * gs + n / 10, r.y() * gs + n / 10, r.x() * gs + n * 9 / 10, r.y() * gs + n * 9 / 10};
                    });
                } else {
                    spalten[i] = context.computeOnClient(mc -> mc.gui.screen() instanceof Karte k ? k.chunklinienSpalten() : new int[0]);
                    bereiche[i] = new int[] {1920 / 20, 1080 / 4, 1920 * 13 / 20, 1080 * 3 / 4};
                }
            }
        } finally {
            context.getInput().resizeWindow(vorher[0], vorher[1]);
            context.runOnClient(mc -> {
                mc.options.guiScale().set(vorher[2]);
                mc.resizeGui();
            });
            context.waitTicks(5);
        }
        return bilder;
    }

    /**
     * Jede senkrechte Chunklinie ist ein Pixel des Geräts breit, auf der Spalte aus {@code spalten}: Über die Zeilen von
     * {@code bereich} (x0, y0, x1, y1) ist sie dunkler als die Spalte rechts daneben, die denselben Block zeigt. Eine Linie von einer
     * Einheit des GUI dunkelte beide gleich, eine links der Kante keine. Nur Linien in {@code bereich}.
     */
    private static void pruefeDuenn(Path bild, int[] spalten, int[] bereich, String wo) throws IOException {
        BufferedImage b = ImageIO.read(bild.toFile());
        double linie = 0, daneben = 0;
        int n = 0;
        for (int x : spalten) {
            if (x < bereich[0] || x + 1 >= bereich[2]) {
                continue;
            }
            for (int y = bereich[1]; y < bereich[3]; y++) {
                linie += hell(b.getRGB(x, y));
                daneben += hell(b.getRGB(x + 1, y));
            }
            n++;
        }
        if (n == 0 || linie > 0.9 * daneben) {
            throw new AssertionError("Chunklinien " + wo + " nicht ein Pixel breit auf der Kante: " + n + " Linien, Helligkeit "
                    + Math.round(linie) + " gegen " + Math.round(daneben) + " daneben");
        }
    }

    /** Die Helligkeit eines Pixels, 0 bis 255. */
    private static double hell(int p) {
        return (p >> 16 & 0xFF) * 0.299 + (p >> 8 & 0xFF) * 0.587 + (p & 0xFF) * 0.114;
    }

    private static void schneide(ClientGameTestContext context, Path bild, Path ziel) {
        int[] fenster = context.computeOnClient(mc -> new int[] {
            mc.getWindow().getGuiScale(), mc.getWindow().getGuiScaledWidth()});
        int gs = fenster[0];
        int x = (fenster[1] - Minimap.GROESSE - 4 - 1) * gs, y = 3 * gs, seite = (Minimap.GROESSE + 2) * gs;
        try {
            BufferedImage ganz = ImageIO.read(bild.toFile());
            ImageIO.write(ganz.getSubimage(x, y, seite, seite), "png", ziel.toFile());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
