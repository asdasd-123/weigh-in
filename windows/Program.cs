using System.Diagnostics;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Media;
using System.Windows.Threading;

class Program
{
    [STAThread]
    static void Main(string[] args)
    {
        if(args.Length > 0 && args[0] == "--test") {
            Tests.Run(args);
            return;
        }
        if (args.Length == 2 && args[0] == "--trace") TraceCapture.Path = args[1];
        using var single = new Mutex(true, @"Local\WeighInC20", out bool created);
        if(!created) { MessageBox.Show("Weigh In is already open."); return; }
        try { new Application().Run(new MainWindow()); }
        catch(Exception ex) { MessageBox.Show(ex.Message, "Weigh In"); }
    }
}

public partial class MainWindow : Window
{
    readonly Radio radio = new();
    readonly History history = new();
    readonly Session session = new();
    readonly DispatcherTimer timeout = new() { Interval = TimeSpan.FromSeconds(6) };

    readonly Vitals vitals = new();
    bool failed, settling;
    Entry? current;
    TextBlock? detail;
    decimal? z;
    int? hr;
    bool contactFailed;
    public MainWindow()
    {
        InitializeComponent();
        MaxHeight = SystemParameters.WorkArea.Height;
        foreach(var item in history.Rows) ShowRow(item);
        radio.Reading += (m,t) => Dispatcher.InvokeAsync(() => Receive(m,t));
        radio.Failure += reason => Dispatcher.InvokeAsync(() => {
            failed = true;
            timeout.Stop();
            Status.Text = "Bluetooth unavailable";
            Light.Fill = Brushes.Orange;
            Hint.Text = $"Check your adapter and reopen Weigh In. ({reason})";
        });
        timeout.Tick += (_,_) => { session.End(); Finish(); };
        Loaded += (_,_) => { Ready(); radio.Start(); };
        Closed += (_,_) => { timeout.Stop(); radio.Dispose(); };
    }

    void Ready(string? message = null)
    {
        timeout.Stop();
        settling = false;
        DisplayEstimates();
        Status.Text = "Listening for your scale";
        Hint.Text = message ?? "Step on for weight. Stay on barefoot for optional impedance and heart rate.";
        Number.Text = "– –";
        Resistance.Text = Pulse.Text = "—";
        Light.Fill = Brushes.LightGreen;
    }
    void Finish()
    {
        timeout.Stop();
        if (settling) { Ready("No settled weight received. Nothing saved."); return; }
        if (current == null) return;
        if (z == null) Resistance.Text = "No reading";
        if (hr == null) Pulse.Text = "No reading";
        if (vitals.Error == null)
            Hint.Text = z != null && hr != null ? "All three readings saved. You can step off." :
                "Saved available readings. Listening for the next weigh-in.";
    }

    void Receive(Measurement m, DateTimeOffset at)
    {
        if (failed) return;
        var phase = session.Feed(m,at);
        if (phase == Phase.Ignore) return;
        if (phase == Phase.Waiting) { Finish(); current = null; return; }
        timeout.Stop();
        if (phase == Phase.Measuring) {
            current = null;
            settling = true;
            DisplayEstimates();
            Number.Text = "· · ·";
            Resistance.Text = Pulse.Text = "—";
            Light.Fill = Brushes.Gold;
            Status.Text = "Settling";
            Hint.Text = "Stand still until your weight locks.";
            timeout.Start();
            return;
        }
        if (phase == Phase.Save) {
            settling = false;
            Number.Text = m.Kg.ToString("F2");
            var row = new Entry(at.ToLocalTime(), m.Kg);
            try { history.Add(row); }
            catch(Exception e) {
                Status.Text = "Weight locked but unsaved";
                Light.Fill = Brushes.Orange;
                Hint.Text = "Close the CSV if open. " + e.Message;
                return;
            }
            current = row;
            z = null; hr = null; contactFailed = false;
            detail = ShowRow(row);
            Status.Text = $"Weight saved at {row.At:HH:mm:ss}";
            Light.Fill = Brushes.LightGreen;
        }
        if(current is not Entry saved) return;
        bool changed = phase == Phase.Save || (m.Ohms != null && m.Ohms != z);
        contactFailed |= m.FailedContact;
        z = m.Ohms ?? z;
        hr = m.Bpm ?? hr;
        vitals.Add(saved.At,at.ToLocalTime(),m);
        if(detail != null) Describe(detail,saved);
        if(changed) { DisplayEstimates(); DrawWeeks(); }
        Resistance.Text = z != null ? $"{z:F1} Ω" : contactFailed ? "No reading" : m.TestingContact ? "Measuring…" : "Waiting";
        Pulse.Text = hr != null ? $"{hr} bpm" : contactFailed ? "No reading" : m.TestingPulse ? "Measuring…" : "Waiting";
        Hint.Text = vitals.Error != null ? "Check measurements.csv. Extra readings may be unsaved." :
            z != null && hr != null ? "All three readings saved. You can step off." :
            contactFailed ? "No impedance reading. Your weight is saved." :
            z != null ? "Impedance saved. Stay on for heart rate or step off now." :
            "Step off for weight only, or stay on for the extra readings.";
        if (m.Final) Finish(); else timeout.Start();
    }

    void Describe(TextBlock label, Entry entry)
    {
        var v = vitals.ByTime.GetValueOrDefault(entry.At);
        var fields = new List<string>();
        if(v.Z != null) fields.Add($"{v.Z:F1} Ω");
        if(v.Pulse != null) fields.Add($"{v.Pulse} bpm");
        label.Text = string.Join("   ·   ",fields);
        if(profile?.Compute(entry,v.Z) is Estimates stats) label.Text += "\nEst. " + stats.Summary;
        label.Visibility = fields.Count == 0 ? Visibility.Collapsed : Visibility.Visible;
    }
    TextBlock ShowRow(Entry entry)
    {
        Empty.Visibility = Visibility.Collapsed;
        var line = new Grid { Margin = new Thickness(4,9,6,9) };
        var left = new StackPanel();
        left.Children.Add(new TextBlock { Text = entry.At.ToString("ddd d MMM yyyy   ·   HH:mm:ss"), FontSize = 14 });
        var label = new TextBlock { FontSize = 12, TextWrapping = TextWrapping.Wrap, Foreground = Brushes.Teal, Margin = new Thickness(0,3,0,0) };
        Describe(label,entry);
        left.Children.Add(label);
        line.Children.Add(left);
        line.Children.Add(new TextBlock { Text = $"{entry.Kg:F2} kg", FontSize = 16, FontWeight = FontWeights.SemiBold, HorizontalAlignment = HorizontalAlignment.Right });
        Rows.Children.Insert(0,line);
        return label;
    }
    void OpenFolder(object sender, RoutedEventArgs e) =>
        Process.Start(new ProcessStartInfo(History.Folder) { UseShellExecute = true });
}
