using System.Globalization;
using System.Text.Json;

sealed record TimeFilter(TimeOnly Start,TimeOnly End,bool AllDay)
{
    public static TimeFilter Default => new(new(5,0),new(8,0),false);
    static string FilePath => Path.Combine(History.Folder,"trend-window.json");
    public bool Includes(DateTimeOffset recorded) => AllDay ||
        TimeOnly.FromDateTime(recorded.DateTime).IsBetween(Start,End);
    public static TimeFilter Load()
    {
        try {
            var filter = JsonSerializer.Deserialize<TimeFilter>(File.ReadAllText(FilePath));
            if(filter != null && filter.Start != filter.End) return filter;
        } catch { }
        return Default;
    }
    public void Save()
    {
        File.WriteAllText(FilePath+".tmp", JsonSerializer.Serialize(this));
        File.Move(FilePath+".tmp",FilePath,true);
    }
    public static string Format(TimeOnly time) => time.ToString("HH:mm",CultureInfo.InvariantCulture);
    public static bool Read(string s,out TimeOnly time) =>
        TimeOnly.TryParseExact(s.Trim(),new [] {"H:mm","HH:mm"},CultureInfo.InvariantCulture,DateTimeStyles.None,out time);
}
