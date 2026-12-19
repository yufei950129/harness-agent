package com.harness.agent.kernel;

/**
 * 基于最长公共子序列（LCS）的行级 diff。
 *
 * <p>生成统一风格 diff 文本，并统计新增和删除行数。</p>
 */
public final class LineDiff {

    /** 最大 diff 行数，超过时直接返回提示，避免大文件拖慢页面。 */
    private static final int MAX_LINES = 3000;

    /** 工具类私有构造，禁止实例化。 */
    private LineDiff() {}

    /** 一次 diff 的结果：文本、新增行数、删除行数。 */
    public record Result(String text, int added, int removed) {}

    /** 计算两个文本之间的行级差异。 */
    public static Result diff(String before, String after) {
        String[] a = split(before);
        String[] b = split(after);
        if (a.length > MAX_LINES || b.length > MAX_LINES) {
            return new Result(
                    "(文件过大，已省略逐行 diff)", Math.max(b.length, 0), Math.max(a.length, 0));
        }

        int[][] lcs = new int[a.length + 1][b.length + 1];
        for (int i = a.length - 1; i >= 0; i--) {
            for (int j = b.length - 1; j >= 0; j--) {
                lcs[i][j] =
                        a[i].equals(b[j])
                                ? lcs[i + 1][j + 1] + 1
                                : Math.max(lcs[i + 1][j], lcs[i][j + 1]);
            }
        }

        StringBuilder sb = new StringBuilder();
        int added = 0;
        int removed = 0;
        int i = 0;
        int j = 0;
        while (i < a.length && j < b.length) {
            if (a[i].equals(b[j])) {
                sb.append(' ').append(a[i]).append('\n');
                i++;
                j++;
            } else if (lcs[i + 1][j] >= lcs[i][j + 1]) {
                sb.append('-').append(a[i]).append('\n');
                removed++;
                i++;
            } else {
                sb.append('+').append(b[j]).append('\n');
                added++;
                j++;
            }
        }
        while (i < a.length) {
            sb.append('-').append(a[i++]).append('\n');
            removed++;
        }
        while (j < b.length) {
            sb.append('+').append(b[j++]).append('\n');
            added++;
        }
        return new Result(sb.toString(), added, removed);
    }

    /** 按行拆分文本，保留末尾空行语义。 */
    private static String[] split(String text) {
        if (text == null || text.isEmpty()) {
            return new String[0];
        }
        return text.split("\n", -1);
    }
}
