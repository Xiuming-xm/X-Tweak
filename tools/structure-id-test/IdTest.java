import ink.xiuming.xtweak.feature.seedcrack.SeedCrackIdentifier;

import java.util.HashMap;
import java.util.Map;

/**
 * <b>「扫方块认结构」的离线测试</b>（不进模组 jar）。
 *
 * <p>做法：拿<b>真实调色板</b>（从原版模板提取的）+ 地形方块，模拟一次扫描，
 * 看识别器给出的类型/置信度对不对。用来验证打分口径（占比 vs 命中数、
 * 群系要不要当硬门槛、要不要按模板分开算…）。</p>
 *
 * <p>运行（<b>classpath 里必须有 gson</b>，否则指纹表读不出来）：</p>
 * <pre>
 * javac -cp "F:\X-Tweak\common\build\classes\java\main" -d out tools\structure-id-test\IdTest.java
 * java  -cp "F:\X-Tweak\common\build\classes\java\main;F:\X-Tweak\fabric\src\main\resources;&lt;gson.jar&gt;;out" IdTest
 * </pre>
 *
 * <p>⚠ 注意：这里的「场景」是<b>人工构造</b>的（把某结构的调色板当观测），
 * 真实世界里一个结构是<b>多个 piece 模板</b>拼的、周围还包着地形 ⇒
 * 真实难度比这个测试高。测试通过 ≠ 游戏里一定认对。</p>
 */
public final class IdTest
{
    public static void main(String[] args)
    {
        int failed = 0;

        // 1) 村庄：一个村庄 piece 模板的方块 + 平原地形
        Map<String, Integer> village = new HashMap<>();

        for (String block : SeedCrackIdentifier.signatureOf("village", 25))
        {
            village.merge("minecraft:" + block, 15, Integer::sum);
        }

        village.merge("minecraft:grass_block", 600, Integer::sum);
        village.merge("minecraft:dirt", 400, Integer::sum);
        village.merge("minecraft:oak_log", 60, Integer::sum);
        failed += report("村庄 + 平原地形", village, "villages");

        // 2) 沉船：手写指纹 + 海洋地形
        Map<String, Integer> ship = new HashMap<>();

        for (String block : SeedCrackIdentifier.signatureOf("shipwrecks", 40))
        {
            ship.merge("minecraft:" + block, 20, Integer::sum);
        }

        ship.merge("minecraft:water", 500, Integer::sum);
        ship.merge("minecraft:sand", 200, Integer::sum);
        ship.merge("minecraft:gravel", 100, Integer::sum);
        failed += report("沉船 + 海洋地形", ship, "shipwrecks");

        // 3) 纯海洋：不该认出任何东西
        Map<String, Integer> ocean = new HashMap<>();
        ocean.merge("minecraft:water", 900, Integer::sum);
        ocean.merge("minecraft:sand", 300, Integer::sum);
        ocean.merge("minecraft:gravel", 100, Integer::sum);
        failed += report("纯海洋（不该认）", ocean, null);

        // 4) 冰屋：雪/冰/雪块 + 冷杉木板
        Map<String, Integer> igloo = new HashMap<>();

        for (String block : SeedCrackIdentifier.signatureOf("igloos", 12))
        {
            igloo.merge("minecraft:" + block, 25, Integer::sum);
        }

        igloo.merge("minecraft:snow", 500, Integer::sum);
        igloo.merge("minecraft:snow_block", 200, Integer::sum);
        failed += report("冰屋 + 雪原", igloo, "igloos");

        System.out.println("=== 失败 " + failed + " 项 ===");

        if (failed > 0)
        {
            System.exit(1);
        }
    }

    /** @return 1 = 失败，0 = 通过 */
    private static int report(String label, Map<String, Integer> histogram, String expected)
    {
        SeedCrackIdentifier.Result result = SeedCrackIdentifier.identify(histogram, null);
        boolean ok = expected == null ? result.typeId == null : expected.equals(result.typeId);

        System.out.println((ok ? "[OK] " : "[NG] ") + label
                + " => " + result.typeId
                + " 置信度=" + String.format("%.0f%%", result.confidence * 100)
                + (expected == null ? "（期望：不认）" : "（期望：" + expected + "）"));

        return ok ? 0 : 1;
    }
}
