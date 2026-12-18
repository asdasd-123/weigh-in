using Windows.Devices.Bluetooth.Advertisement;
using Windows.Storage.Streams;

sealed class Radio : IDisposable
{
    readonly BluetoothLEAdvertisementWatcher scanner = new() { ScanningMode = BluetoothLEScanningMode.Active };
    readonly object gate = new();
    ulong? scale;
    public event Action<Measurement, DateTimeOffset>? Reading;
    public event Action<string>? Failure;

    public Radio()
    {
        scanner.Received += OnPacket;
        scanner.Stopped += (s,e) => {
            if (s.Status == BluetoothLEAdvertisementWatcherStatus.Aborted) Failure?.Invoke(e.Error.ToString());
        };
    }
    public void Start() => scanner.Start();

    void OnPacket(BluetoothLEAdvertisementWatcher sender, BluetoothLEAdvertisementReceivedEventArgs e)
    {
        lock(gate)
        try {
            // Windows reports the scan response (name) and the weight separately.
            if (scale is null && e.Advertisement.LocalName.Equals("eufy T9130", StringComparison.OrdinalIgnoreCase))
                scale = e.BluetoothAddress;
            if (e.BluetoothAddress != scale) return;
            foreach(var m in e.Advertisement.ManufacturerData)
            {
                if(m.Data.Length is not (18 or 24)) continue; // The company field changes even within a weigh-in.
                var data = new byte[m.Data.Length];
                using(var reader = DataReader.FromBuffer(m.Data)) reader.ReadBytes(data);
                TraceCapture.Record(data,e.Timestamp);
                if (Measurement.Parse(data) is Measurement result) Reading?.Invoke(result, e.Timestamp);
            }
        } catch(Exception ex) { Failure?.Invoke(ex.Message); }
    }
    public void Dispose() { scanner.Received -= OnPacket; scanner.Stop(); }
}
