using System.Windows;
using System.Windows.Controls;
using System.Windows.Media;

public partial class MainWindow
{
    Profile? profile = Profile.Load();

    void EditProfile(object sender, RoutedEventArgs e)
    {
        var box = new ProfileWindow(profile) { Owner = this };
        if(box.ShowDialog()!=true) return;
        profile = box.Result;
        Rows.Children.Clear();
        foreach(var row in history.Rows) {
            var label = ShowRow(row);
            if(row == current) detail = label;
        }
        DisplayEstimates();
        DrawWeeks();
    }

    void DisplayEstimates()
    {
        ProfileButton.Content = profile == null ? "Set profile" : profile.BirthDate == null ? "Add birth date" : "Edit profile";
        EstimateTitle.Text = "Body estimates";
        EstimateText.Text = profile == null ? "Set a profile to estimate body fat and muscle mass." :
            "Estimates appear with impedance.";
        if(profile == null || settling) return;
        if(profile.BirthDate == null) { EstimateText.Text = "Add your birth date to resume estimates."; return; }
        var target = current ?? history.Rows.LastOrDefault();
        var ohms = current.HasValue ? z : vitals.ByTime.GetValueOrDefault(target.At).Z;
        if(profile.Compute(target,ohms) is not Estimates stats) return;
        EstimateTitle.Text = (current.HasValue ? "Estimates" : $"Last estimates · {target.At:dd MMM HH:mm}") + "   /   Wu and Eufy P3 models";
        EstimateText.Text = stats.Summary;
    }

    TimeFilter window = TimeFilter.Load();
    void SetHours()
    {
        WholeDay.IsChecked = window.AllDay;
        FromTime.Text = TimeFilter.Format(window.Start);
        UntilTime.Text = TimeFilter.Format(window.End);
        FromTime.IsEnabled = UntilTime.IsEnabled = !window.AllDay;
        Period.Text = window.AllDay ? "All times included" :
            $"From {FromTime.Text} until just before {UntilTime.Text} · local time at weigh-in";
        Period.Foreground = Brushes.Teal;
    }
    void ToggleHours(object sender, RoutedEventArgs e) =>
        FromTime.IsEnabled = UntilTime.IsEnabled = WholeDay.IsChecked != true;
    void ApplyHours(object sender, RoutedEventArgs e)
    {
        var proposed = window with { AllDay = true };
        if (WholeDay.IsChecked != true) {
            if(!TimeFilter.Read(FromTime.Text,out var start) || !TimeFilter.Read(UntilTime.Text,out var end) || start == end) {
                Period.Text = "Use two different times in 24-hour HH:mm format. Filter unchanged.";
                Period.Foreground = Brushes.Firebrick;
                return;
            }
            proposed = new(start,end,false);
        }
        try { proposed.Save(); }
        catch(Exception) { Period.Text = "Could not save window. Filter unchanged."; return; }
        window = proposed;
        SetHours();
        DrawWeeks();
    }
    void ListMode(object sender, RoutedEventArgs e)
    {
        bool show = sender == WeekButton;
        if(show) SetHours();
        WeekPanel.Visibility = show ? Visibility.Visible : Visibility.Collapsed;
        Brush selected = new SolidColorBrush(Color.FromRgb(214,236,229));
        WeekButton.Background = show ? selected : Brushes.Transparent;
        HistoryButton.Background = show ? Brushes.Transparent : selected;
        WeekButton.FontWeight = show ? FontWeights.SemiBold : FontWeights.Normal;
        HistoryButton.FontWeight = show ? FontWeights.Normal : FontWeights.SemiBold;
        DrawWeeks();
    }

    void DrawWeeks()
    {
        if(WeekPanel.Visibility != Visibility.Visible) return;
        Weeks.Children.Clear();
        void Line(string message, bool title=false) => Weeks.Children.Add(new TextBlock {
            Text=message, TextWrapping=TextWrapping.Wrap, FontSize=title?15:13,
            FontWeight=title ? FontWeights.SemiBold : FontWeights.Normal,
            Margin=new Thickness(3,title?11:4,3,2)
        });
        Line("Weeks start Monday. Each day counts once.");
        var eligible = history.Rows.Where(r=>window.Includes(r.At)).ToList();
        if(eligible.Count==0) { Line("No readings in this window yet.",true); return; }
        var days = eligible.GroupBy(r=>r.At.Date).Select(g=>{
            var stats = g.Select(r=>profile?.Compute(r,vitals.ByTime.GetValueOrDefault(r.At).Z)).OfType<Estimates>().ToList();
            return new {
                Monday=g.Key.AddDays(-(((int)g.Key.DayOfWeek+6)%7)),
                Weight=g.Average(r=>r.Kg),
                Fat=stats.Average(x=>x.FootFat),
                P3=stats.Average(x=>(double?)x.P3Fat),
                Muscle=stats.Average(x=>(double?)x.Muscle)
            };
        });
        foreach(var group in days.GroupBy(x=>x.Monday).OrderByDescending(g=>g.Key)) {
            Line($"{group.Key:dd MMM yyyy}    ·    {group.Average(x=>x.Weight):F2} kg    ·    {group.Count()}d",true);
            if(group.Average(x=>x.Muscle) is double muscle) {
                var stats = new Estimates(group.Average(x=>x.Fat),group.Average(x=>x.P3)!.Value,muscle);
                Line($"Estimates from {group.Count(x=>x.Muscle.HasValue)}d   ·   {stats.Summary}");
            }
        }
    }
}
