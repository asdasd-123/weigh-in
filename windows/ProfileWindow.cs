using System.Globalization;
using System.Windows;
public partial class ProfileWindow : Window
{
    internal Profile? Result {get;private set;}
    internal ProfileWindow(Profile? p)
    {
        InitializeComponent();
        ClearButton.IsEnabled = p != null;
        if(p == null) return;
        HeightBox.Text = p.HeightCm.ToString();
        BirthBox.Text = p.BirthDate?.ToString("dd/MM/yyyy",CultureInfo.InvariantCulture) ?? "";
        SexBox.SelectedIndex = p.Male ? 1 : 0;
        AthleteBox.IsChecked = p.Athlete;
    }

    internal static bool ParseBirthDate(string text, out DateOnly dob) =>
        DateOnly.TryParseExact(text.Trim(), "d/M/yyyy", CultureInfo.InvariantCulture, DateTimeStyles.None, out dob);

    void Save(object sender, RoutedEventArgs e)
    {
        if(!int.TryParse(HeightBox.Text,out int height) || height is <90 or >220) {
            Feedback.Text = "Enter a whole height from 90 to 220 cm."; return;
        }
        if(!ParseBirthDate(BirthBox.Text,out var birth)) {
            Feedback.Text = "Enter a valid date of birth as DD/MM/YYYY."; return;
        }
        if(Profile.AgeOn(birth,DateOnly.FromDateTime(DateTime.Today)) is <18 or >99) {
            Feedback.Text = "Body estimates are available for ages 18 to 99."; return;
        }
        if(SexBox.SelectedIndex < 0) { Feedback.Text = "Choose the sex for the equations."; return; }
        Commit(new(height,birth,SexBox.SelectedIndex==1,AthleteBox.IsChecked==true));
    }
    void Clear(object sender, RoutedEventArgs e) => Commit(null);
    void Commit(Profile? p)
    {
        try { Profile.Store(p); Result = p; DialogResult = true; }
        catch(Exception ex) { Feedback.Text = ex.Message; }
    }
}
