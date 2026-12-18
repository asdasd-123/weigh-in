enum Phase { Waiting, Measuring, Save, Update, Ignore }

sealed class Session
{
    DateTimeOffset last = DateTimeOffset.MinValue;
    DateTimeOffset saved = DateTimeOffset.MinValue;
    bool active;
    int locked;
    public void End() { active = false; locked = 0; }
    public Phase Feed(Measurement m, DateTimeOffset time)
    {
        if (time < last) return Phase.Ignore;
        if ((time - last).TotalSeconds > 6) End();
        last = time;
        if (m.Hundredths == 0) {
            End();
            return Phase.Waiting;
        }
        if (!m.Settled && !m.Final) {
            if ((time - saved).TotalSeconds < 5) return Phase.Ignore;
            locked = 0;
            active = true;
            return Phase.Measuring;
        }
        if (!m.Settled) return Phase.Ignore;
        if (active) {
            active = false;
            saved = time;
            locked = m.Hundredths;
            return Phase.Save;
        }
        if (locked != m.Hundredths || (time-saved).TotalSeconds > 45) return Phase.Ignore;
        return Phase.Update;
    }
}
