# Weigh In for Windows

The desktop companion uses WPF and Windows Bluetooth LE. Install the .NET 8 SDK on Windows x64 to build. A framework-dependent build needs the [.NET 8 Desktop Runtime](https://dotnet.microsoft.com/en-us/download/dotnet/8.0).

From this directory in PowerShell, run

```powershell
dotnet publish .\WeighIn.csproj -c Release -o .\build
$check = Start-Process .\build\WeighIn.exe -ArgumentList '--test' -PassThru -Wait
if ($check.ExitCode -ne 0) { throw 'Self-test failed' }
.\build\WeighIn.exe
```

The self-test uses a temporary folder, synthetic measurements and no live scan. The normal app listens while open, including when minimised. Closing it stops the scan.

## Profile and history

- **Set profile** enables [body estimates](../docs/estimates.md). Enter a birth date in DD/MM/YYYY format, height in centimetres and the sex used by the model. Edit or clear the profile at any time.
- **Weekly averages** uses the local time at weight lock. Change the time window or choose **All day**, then select **Apply**. Each day has equal weight in a Monday–Sunday week. The filter affects the view only.
- **Show data folder** opens `%LOCALAPPDATA%\WeighIn-C20`. The first column of `measurements.csv` refers to the timestamp in `weights.csv`. A blank cell indicates no new value in that event.

To remove a reading, close Weigh In and remove the matching timestamp from both CSV files, keeping the headers. Close any spreadsheet editor before reopening Weigh In. A locked CSV can prevent saving.
