package com.icity.app;

/** 零依赖测试断言器：每条断言计 1 个用例，失败不中断、最后统一汇总退出码。 */
final class Assert {

    private static int total;
    private static int failed;

    private Assert() {
    }

    static void ok(String name, boolean cond) {
        total++;
        if (cond) {
            System.out.println("  PASS  " + name);
        } else {
            failed++;
            System.out.println("  FAIL  " + name);
        }
    }

    static void eq(String name, Object expected, Object actual) {
        boolean same = expected == null ? actual == null : expected.equals(actual);
        total++;
        if (same) {
            System.out.println("  PASS  " + name);
        } else {
            failed++;
            System.out.println("  FAIL  " + name + "  expected=<" + expected + "> actual=<" + actual + ">");
        }
    }

    static int total() {
        return total;
    }

    static int failed() {
        return failed;
    }
}
