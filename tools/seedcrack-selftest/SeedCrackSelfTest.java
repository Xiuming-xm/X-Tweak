import ink.xiuming.xtweak.feature.seedcrack.SeedCrackLift;
import ink.xiuming.xtweak.feature.seedcrack.SeedCrackObservations;
import ink.xiuming.xtweak.feature.seedcrack.StructureSets;

import java.util.ArrayList;
import java.util.List;

/**
 * 种子破解求解器的<b>离线自测</b>（不进模组 jar）。
 *
 * <p>做法：随机取一个 48 位世界种子 ⇒ 用原版公式「正演」出若干结构位置 ⇒
 * 把这些位置当成观测喂给 {@link SeedCrackLift} ⇒ 检查它能不能把种子解出来。</p>
 *
 * <p>运行方式（需要先 {@code :common:compileJava}）：</p>
 * <pre>
 * javac -cp "F:\X-Tweak\common\build\classes\java\main" -d out tools\seedcrack-selftest\SeedCrackSelfTest.java
 * java  -cp "F:\X-Tweak\common\build\classes\java\main;F:\X-Tweak\fabric\src\main\resources;out" SeedCrackSelfTest
 * </pre>
 */
public final class SeedCrackSelfTest
{
    public static void main(String[] args) throws Exception
    {
        int rounds = args.length > 0 ? Integer.parseInt(args[0]) : 1;
        int obsPerType = args.length > 1 ? Integer.parseInt(args[1]) : 3;

        java.util.Random random = new java.util.Random(20261022L);

        int solved = 0;
        int failed = 0;

        for (int round = 0; round < rounds; round++)
        {
            long worldSeed = random.nextLong() & 281474976710655L;

            List<StructureSets.Type> types = new ArrayList<>();

            for (StructureSets.Type type : StructureSets.solvable())
            {
                types.add(type);
            }

            System.out.println("=== 第 " + (round + 1) + " 轮：真实世界种子 = " + worldSeed
                    + "（hex " + Long.toHexString(worldSeed) + "）===");

            List<SeedCrackLift.Obs> constraints = new ArrayList<>();
            int obsCount = 0;

            for (StructureSets.Type type : types)
            {
                List<SeedCrackObservations.StructureObservation> observations = new ArrayList<>();

                for (int i = 0; i < obsPerType; i++)
                {
                    int regionX = random.nextInt(400) - 200;
                    int regionZ = random.nextInt(400) - 200;
                    long[] chunk = StructureSets.predictChunk(worldSeed, regionX, regionZ, type);

                    observations.add(new SeedCrackObservations.StructureObservation(
                            (int) chunk[0], (int) chunk[1], type.templateSize[0], type.templateSize[2], true));
                }

                SeedCrackLift.expand(observations, type, constraints);
                obsCount += observations.size();
            }

            System.out.println("  观测 " + obsCount + " 条，类型 " + types.size() + " 个");

            long start = System.currentTimeMillis();
            List<Long> candidates = SeedCrackLift.solve(constraints, 0L, null);
            long cost = System.currentTimeMillis() - start;

            boolean hit = candidates.contains(worldSeed);

            System.out.println("  候选 " + candidates.size() + " 个，耗时 " + cost + " ms ⇒ "
                    + (hit ? "★ 命中真种子" : "✘ 没解出"));

            if (hit)
            {
                solved++;
            }
            else
            {
                failed++;
                System.out.println("    候选: " + candidates);
            }
        }

        System.out.println("=== 汇总：成功 " + solved + " / 失败 " + failed + " ===");

        if (failed > 0)
        {
            System.exit(1);
        }
    }
}
