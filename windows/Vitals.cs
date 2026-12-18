using System.Globalization;

// The timestamp of the locked weight is the join key. The original weights CSV stays intact.
sealed class Vitals
{
    static string FileName => Path.Combine(History.Folder, "measurements.csv");
    public readonly Dictionary<DateTimeOffset, (decimal? Z, int? Pulse)> ByTime = new();
    public string? Error;
    public Vitals()
    {
        try {
            if(!File.Exists(FileName)) return;
            foreach(var line in File.ReadLines(FileName).Skip(1)) {
                var parts = line.Split(',');
                if(parts.Length != 4 || !DateTimeOffset.TryParseExact(parts[0],"o",CultureInfo.InvariantCulture,DateTimeStyles.None,out var key)) continue;
                var values = ByTime.GetValueOrDefault(key);
                if(decimal.TryParse(parts[2],NumberStyles.Number,CultureInfo.InvariantCulture,out var z)) values.Z = z;
                if(int.TryParse(parts[3],out var hr)) values.Pulse = hr;
                ByTime[key] = values;
            }
        } catch(Exception e) { Error = e.Message; }
    }
    public void Add(DateTimeOffset key, DateTimeOffset at, Measurement m)
    {
        var previous = ByTime.GetValueOrDefault(key);
        decimal? z = m.Ohms != previous.Z ? m.Ohms : null;
        int? pulse = m.Bpm != previous.Pulse ? m.Bpm : null;
        if(z == null && pulse == null) return;
        try {
            string header = File.Exists(FileName) && new FileInfo(FileName).Length > 0 ? "" : "weight_time,received_time,impedance_ohm,heart_rate_bpm\r\n";
            File.AppendAllText(FileName,header + FormattableString.Invariant($"{key:o},{at:o},{z:F1},{pulse}\r\n"));
            ByTime[key] = (z ?? previous.Z, pulse ?? previous.Pulse);
            Error = null;
        } catch(Exception e) { Error = e.Message; }
    }
}
