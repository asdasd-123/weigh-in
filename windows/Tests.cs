static class Tests
{
    public static void Run(string[] args)
    {
        var session = new Session();
        DateTimeOffset start = DateTimeOffset.Now;
        Phase Send(int second, int flags, int weight, int status=0) =>
            session.Feed(new(100,(byte)flags,(byte)status,weight), start.AddSeconds(second));
        Measurement Sample(byte flags, byte hr, int length = 24) {
            var bytes = new byte[24];
            bytes[10] = flags;
            bytes[12] = 0x58; bytes[13] = 0x1b;
            bytes[15] = hr;
            bytes[17] = 0x89; bytes[18] = 0x13;
            return Measurement.Parse(bytes.AsSpan(0,length))!.Value;
        }
        var p = new Profile(180,new DateOnly(1996,6,1),true,false);
        var q = new Profile(165,new DateOnly(1971,6,1),false,true);
        var birthday = new Entry(At(0,15),72m);
        var first = p.Compute(birthday,500m);
        DateTimeOffset At(int hour,int minute) => new(2026,6,1,hour,minute,0,TimeSpan.FromHours(1));
        var overnight = new TimeFilter(new TimeOnly(22,0),new TimeOnly(2,0),false);
        bool ok = ProfileWindow.ParseBirthDate("01/06/1996", out var dob) && dob == p.BirthDate &&
            !ProfileWindow.ParseBirthDate("29/02/1997",out _) &&
            Profile.AgeOn(dob,new(2026,5,31)) == 29 && Profile.AgeOn(dob,new(2026,6,1)) == 30 &&
            Profile.AgeOn(new(2000,2,29),new(2025,2,28)) == 25 &&
            Profile.AgeOn(new(2000,2,29),new(2024,2,28)) == 23 &&
            p.Compute(birthday with {At=birthday.At.AddMinutes(-30)},500m)?.FootFat < first?.FootFat &&
            (p with {BirthDate=null}).Compute(birthday,500m) == null &&
            TimeFilter.Read("5:00",out var t1) && t1.Hour == 5 &&
            TimeFilter.Read("08:00",out var t2) && t2.Hour == 8 &&
            !TimeFilter.Read("25:00",out _) &&
            !TimeFilter.Default.Includes(At(4,59)) && TimeFilter.Default.Includes(At(5,0)) &&
            TimeFilter.Default.Includes(At(7,59)) && !TimeFilter.Default.Includes(At(8,0)) &&
            overnight.Includes(At(23,59)) && overnight.Includes(At(1,59)) && !overnight.Includes(At(2,0)) &&
            (overnight with {AllDay=true}).Includes(At(14,0)) &&
            first is { P3Fat:18.3, Muscle:56.0, FootFat: >20.38 and <20.40 } &&
            q.Compute(new Entry(At(6,0),62m),600m) is { P3Fat:29.6, Muscle:41.1, FootFat: >41.77 and <41.78 } &&
            p.Compute(birthday,null) == null &&
            (p with {BirthDate=new DateOnly(1946,6,1)}).Compute(birthday,500m)?.FootFat == null &&
            Measurement.Parse(new byte[13]) == null &&
            Measurement.Parse(new byte[14]) == null &&
            Send(0,5,7000) == Phase.Ignore &&
            Send(1,1,6700) == Phase.Measuring &&
            Send(2,1,6700) == Phase.Measuring &&
            Send(3,5,6900) == Phase.Save &&
            Send(4,5,6900) == Phase.Update &&
            Send(5,0x25,7000) == Phase.Ignore &&
            Send(6,0x25,6900) == Phase.Update &&
            Send(10,0xe5,6900,128) == Phase.Update &&
            Send(11,13,0) == Phase.Waiting &&
            Send(12,0xe5,6900,128) == Phase.Ignore &&
            Send(20,1,6800) == Phase.Measuring &&
            Send(21,21,6900) == Phase.Save &&
            Send(35,1,6700) == Phase.Measuring &&
            Send(42,5,6900) == Phase.Ignore &&
            Sample(0x35,95).Ohms == null &&
            Sample(0x25,95,18).Ohms == null &&
            Sample(0x25,95).Ohms == 500.1m &&
            Sample(0x65,95).Bpm == null &&
            Sample(0xa5,0).Bpm == null &&
            Sample(0xa5,72).Bpm == 72 &&
            Sample(0xe5,0).Ohms == 500.1m;
        if(ok) ok = MainWindow.TestTrends();
        Console.WriteLine(ok ? "Passed" : "Failed");
        Environment.ExitCode = ok ? 0 : 1;
    }
}



public partial class MainWindow
{
    internal static bool TestTrends()
    {
        // Isolated test profile. Never show the window or start Bluetooth.
        History.TestFolder = Directory.CreateTempSubdirectory("WeighInFixture-").FullName;
        var first = new DateTimeOffset(2025,2,10,6,30,0,TimeSpan.Zero);
        if(Path.GetDirectoryName(History.Csv) != History.TestFolder) throw new InvalidOperationException();
        var h = new History();
        h.Add(new Entry(first,72));
        h.Add(new Entry(first.AddMinutes(15),74));
        h.Add(new Entry(first.AddHours(9),80));
        h.Add(new Entry(first.AddDays(1),71));
        var v = new Vitals();
        v.Add(first,first.AddSeconds(4),new(0,37,0,7200,500m));
        v.Add(first,first.AddSeconds(9),new(0,165,0,7200,500m,70));
        Profile.Store(new(180,new DateOnly(1995,2,10),true,false));
        var view = new MainWindow();
        var dialog = new ProfileWindow(view.profile);
        view.ListMode(view.WeekButton, new());
        string Caption() => ((System.Windows.Controls.TextBlock)view.Weeks.Children[1]).Text;
        bool pass = Caption().Contains(72m.ToString("F2")) && view.Weeks.Children.Count==3 &&
            ((System.Windows.Controls.TextBlock)view.Weeks.Children[2]).Text.Contains(56m.ToString("F1"));
        view.FromTime.Text = "14:00";
        view.UntilTime.Text = "17:00";
        view.ApplyHours(view,new());
        pass &= Caption().Contains(80m.ToString("F2")) && view.Weeks.Children.Count==2 &&
            TimeFilter.Load().Start.Hour == 14 && view.Rows.Children.Count==4;
        view.WholeDay.IsChecked=true;
        view.ApplyHours(view,new());
        pass &= TimeFilter.Load().AllDay && Caption().Contains((73.166666m).ToString("F2"));
        dialog.Close();
        view.Close();
        return pass;
    }
}
