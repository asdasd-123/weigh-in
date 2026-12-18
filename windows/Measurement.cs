using System.Buffers.Binary;

readonly record struct Measurement(uint Clock, byte Flags, byte Status, int Hundredths, decimal? Ohms=null, int? Bpm=null)
{
    public bool Settled => (Flags & 4) != 0;
    public bool Final => (Status & 128) != 0;
    public bool FailedContact => (Flags & 0x30) == 0x30;
    public bool TestingContact => (Flags & 0x10) != 0;
    public bool TestingPulse => (Flags & 0xc0) != 0;
    public decimal Kg => Hundredths / 100m;
    public static Measurement? Parse(ReadOnlySpan<byte> data)
    {
        if(data.Length < 14 || (data[10] & 1) == 0) return null;
        int weight = BinaryPrimitives.ReadUInt16LittleEndian(data[12..]);
        if(weight > 20000) return null;
        byte flags = data[10];
        // 0x35 means failed contact, even if the long packet contains a number.
        int z = (flags & 0x30) == 0x20 && data.Length >= 19
            ? BinaryPrimitives.ReadUInt16LittleEndian(data[17..]) : 0;
        int hr = (flags & 0x80) != 0 && (flags & 0x30) != 0x30 && data.Length >= 16 ? data[15] : 0;
        return new(BinaryPrimitives.ReadUInt32LittleEndian(data[6..]), flags, data[11], weight,
            z is > 0 and < 65535 ? z/10m : null, hr is > 0 and < 255 ? hr : null);
    }
}
