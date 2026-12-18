// Optional local protocol test. Normally disabled. Excludes the device ID.
static class TraceCapture
{
    public static string? Path;
    static readonly DateTimeOffset until = DateTimeOffset.Now.AddMinutes(10);
    static string previous = "";
    public static void Record(byte[] bytes, DateTimeOffset time)
    {
        if (Path == null || time > until) return;
        var tail = Convert.ToHexString(bytes.AsSpan(10));
        if (previous == tail) return;
        previous = tail;
        try { File.AppendAllText(Path, $"{time:O} {tail}\n"); }
        catch { Path = null; }
        if ((bytes[11] & 128) != 0) Path = null;
    }
}
