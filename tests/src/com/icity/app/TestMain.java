package com.icity.app;

/** 测试入口：跑完 A 类（纯逻辑）+ B 类（结构断言），汇总并按失败数决定退出码。 */
public final class TestMain {

    public static void main(String[] args) {
        UpdateCheckerTest.run();
        DiaryTest.run();
        V19LogicTest.run();
        V110LogicTest.run();
        V111LogicTest.run();
        V113LogicTest.run();
        V114LogicTest.run();
        V115LogicTest.run();
        V116LogicTest.run();
        V118LogicTest.run();
        V119LogicTest.run();
        V121LogicTest.run();
        V123LogicTest.run();
        StaticGuardTest.run();
        int total = Assert.total();
        int failed = Assert.failed();
        System.out.println();
        System.out.println("TOTAL " + total + "  PASS " + (total - failed) + "  FAIL " + failed);
        if (failed > 0) System.exit(1);
    }
}
