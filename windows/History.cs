using System.Globalization;

readonly record struct Entry(DateTimeOffset At, decimal Kg)
{
    public override string ToString() => FormattableString.Invariant($"{At:o},{Kg:F2}");
}

sealed class History
{
    internal static string? TestFolder;
    public static string Folder => TestFolder ?? Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "WeighIn-C20");
    public static string Csv => Path.Combine(Folder, "weights.csv");
    public List<Entry> Rows {get;} = new();
    public History()
    {
        Directory.CreateDirectory(Folder);
        if (!File.Exists(Csv)) return;
        foreach(string line in File.ReadLines(Csv).Skip(1)) {
            if(string.IsNullOrWhiteSpace(line)) continue;
            var parts = line.Split(',');
            Rows.Add(new(DateTimeOffset.ParseExact(parts[0],"o",CultureInfo.InvariantCulture), decimal.Parse(parts[1], CultureInfo.InvariantCulture)));
        }
    }
    public void Add(Entry row)
    {
        string prefix = File.Exists(Csv) && new FileInfo(Csv).Length > 0 ? "" : "time,weight_kg\r\n";
        File.AppendAllText(Csv, prefix + row + "\r\n");
        Rows.Add(row);
    }
}
