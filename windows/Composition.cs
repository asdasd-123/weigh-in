using System.Text.Json;

sealed record Profile(int HeightCm, DateOnly? BirthDate, bool Male, bool Athlete)
{
    static string FilePath => Path.Combine(History.Folder,"profile.json");
    public static Profile? Load()
    {
        try {
            var p = JsonSerializer.Deserialize<Profile>(File.ReadAllText(FilePath));
            return p is {HeightCm: >=90 and <=220} ? p : null;
        } catch { return null; }
    }
    public static void Store(Profile? p)
    {
        if(p == null) { File.Delete(FilePath); return; }
        File.WriteAllText(FilePath+".tmp",JsonSerializer.Serialize(p));
        File.Move(FilePath+".tmp",FilePath,true);
    }

    public static int AgeOn(DateOnly birth, DateOnly day)
    {
        int years = day.Year - birth.Year;
        return day < birth.AddYears(years) ? years - 1 : years;
    }

    public Estimates? Compute(Entry entry, decimal? impedance)
    {
        if(BirthDate is not DateOnly birth) return null;
        int age = AgeOn(birth,DateOnly.FromDateTime(entry.At.Date));
        if(age is <18 or >99) return null;
        decimal weight = entry.Kg;
        if(impedance is null or <200 or >1200 || weight is <10 or >200) return null;
        double kg = (double)weight, z = (double)impedance;
        // Wu et al., Nutr J 2015, doi:10.1186/s12937-015-0041-0. Standing foot-to-foot.
        double ffm = 13.055 + 0.204*kg + 0.394*HeightCm*HeightCm/z - 0.136*age + (Male ? 8.125 : 0);
        double? fat = age <= 75 && ffm > 0 && ffm < kg ? 100*(kg-ffm)/kg : null;

        // P3-compatible v3, adapted from Skriipt under MIT. See LICENSE-Skriipt.txt.
        int w = (int)(weight*10);
        double raw = Math.Pow(HeightCm/100.0,2)*9.058 + 12.226 + w*0.032 - z*0.0068 - age*0.0542;
        double lean = raw - (Male ? 0.8 : age<50 ? 9.25 : 7.25);
        if(Male) {
            if(w<610) lean *= 0.98;
        } else {
            if(w<500) lean *= 1.02;
            if(w>600) lean *= 0.96;
            if(HeightCm>160) lean *= 1.03;
        }
        double mass = w/10.0 - lean;
        if(Athlete) mass = Male ? mass*0.778-0.93 : mass*0.992-1.5;
        int perThousand = (int)Math.Clamp(mass*10000/w,50,750);
        int bone = (int)(raw*0.5158 - (Male ? 1.802 : 2.4569));
        bone += bone<23 ? -1 : 1;
        if(Athlete) bone += bone<20 ? 1 : bone<30 ? 2 : 3;
        int muscle = w - w*perThousand/1000 - bone;
        if(muscle<=0 || muscle>=w) return null;
        return new(fat,perThousand/10.0,muscle/10.0);
    }
}

sealed record Estimates(double? FootFat, double P3Fat, double Muscle)
{
    public string Foot => FootFat.HasValue ? $"{FootFat:F1}%" : "—";
    public string Summary => $"Fat {Foot}    ·    P3 fat {P3Fat:F1}%    ·    P3 muscle {Muscle:F1} kg";
}
