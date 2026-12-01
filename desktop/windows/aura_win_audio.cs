using System;
using System.Collections.Concurrent;
using System.Diagnostics;
using System.Globalization;
using System.IO;
using System.Reflection;
using System.Runtime.InteropServices;
using System.Text;
using System.Threading;

[assembly: AssemblyTitle("Aura Music Audio Engine")]
[assembly: AssemblyDescription("Native WASAPI / libmpv audio playback service for Aura Music Desktop")]
[assembly: AssemblyCompany("Vikram Bhardwaj")]
[assembly: AssemblyProduct("Aura Music")]
[assembly: AssemblyCopyright("Copyright © 2026 Vikram Bhardwaj")]
[assembly: AssemblyVersion("1.0.0.0")]
[assembly: AssemblyFileVersion("1.0.0.0")]

namespace AuraWinAudio
{
    internal static class NativeMpv
    {
        public const int MPV_FORMAT_NONE = 0;
        public const int MPV_FORMAT_STRING = 1;
        public const int MPV_FORMAT_FLAG = 3;
        public const int MPV_FORMAT_INT64 = 4;
        public const int MPV_FORMAT_DOUBLE = 5;

        public const int MPV_EVENT_NONE = 0;
        public const int MPV_EVENT_SHUTDOWN = 1;
        public const int MPV_EVENT_LOG_MESSAGE = 2;
        public const int MPV_EVENT_START_FILE = 6;
        public const int MPV_EVENT_END_FILE = 7;
        public const int MPV_EVENT_FILE_LOADED = 8;
        public const int MPV_EVENT_SEEK = 20;
        public const int MPV_EVENT_PLAYBACK_RESTART = 21;

        public const int MPV_END_FILE_REASON_EOF = 0;
        public const int MPV_END_FILE_REASON_STOP = 2;
        public const int MPV_END_FILE_REASON_QUIT = 3;
        public const int MPV_END_FILE_REASON_ERROR = 4;

        [StructLayout(LayoutKind.Sequential)]
        public struct MpvEvent
        {
            public int event_id;
            public int error;
            public ulong reply_userdata;
            public IntPtr data;
        }

        [StructLayout(LayoutKind.Sequential)]
        public struct MpvEventLogMessage
        {
            public IntPtr prefix;
            public IntPtr level;
            public IntPtr text;
            public int log_level;
        }

        [StructLayout(LayoutKind.Sequential)]
        public struct MpvEventEndFile
        {
            public int reason;
            public int error;
            public long playlist_entry_id;
        }

        [DllImport("kernel32.dll", CharSet = CharSet.Unicode, SetLastError = true)]
        public static extern bool SetDllDirectory(string lpPathName);

        [DllImport("libmpv-2.dll", CallingConvention = CallingConvention.Cdecl)]
        public static extern IntPtr mpv_create();

        [DllImport("libmpv-2.dll", CallingConvention = CallingConvention.Cdecl)]
        public static extern int mpv_initialize(IntPtr ctx);

        [DllImport("libmpv-2.dll", CallingConvention = CallingConvention.Cdecl)]
        public static extern void mpv_terminate_destroy(IntPtr ctx);

        [DllImport("libmpv-2.dll", CallingConvention = CallingConvention.Cdecl)]
        public static extern int mpv_set_option_string(IntPtr ctx, byte[] name, byte[] data);

        [DllImport("libmpv-2.dll", CallingConvention = CallingConvention.Cdecl)]
        public static extern int mpv_set_property_string(IntPtr ctx, byte[] name, byte[] data);

        [DllImport("libmpv-2.dll", CallingConvention = CallingConvention.Cdecl)]
        public static extern int mpv_set_property(IntPtr ctx, byte[] name, int format, ref double data);

        [DllImport("libmpv-2.dll", CallingConvention = CallingConvention.Cdecl)]
        public static extern int mpv_get_property(IntPtr ctx, byte[] name, int format, out double data);

        [DllImport("libmpv-2.dll", CallingConvention = CallingConvention.Cdecl)]
        public static extern int mpv_get_property(IntPtr ctx, byte[] name, int format, out int data);

        [DllImport("libmpv-2.dll", CallingConvention = CallingConvention.Cdecl)]
        public static extern int mpv_command(IntPtr ctx, IntPtr[] args);

        [DllImport("libmpv-2.dll", CallingConvention = CallingConvention.Cdecl)]
        public static extern IntPtr mpv_wait_event(IntPtr ctx, double timeout);

        [DllImport("libmpv-2.dll", CallingConvention = CallingConvention.Cdecl)]
        public static extern void mpv_wakeup(IntPtr ctx);

        [DllImport("libmpv-2.dll", CallingConvention = CallingConvention.Cdecl)]
        public static extern IntPtr mpv_error_string(int error);

        [DllImport("libmpv-2.dll", CallingConvention = CallingConvention.Cdecl)]
        public static extern int mpv_request_log_messages(IntPtr ctx, byte[] min_level);

        public static byte[] Utf8(string s)
        {
            if (s == null) s = "";
            byte[] src = Encoding.UTF8.GetBytes(s);
            byte[] buf = new byte[src.Length + 1];
            Buffer.BlockCopy(src, 0, buf, 0, src.Length);
            buf[src.Length] = 0;
            return buf;
        }

        public static string PtrToUtf8(IntPtr ptr)
        {
            if (ptr == IntPtr.Zero) return "";
            int len = 0;
            while (Marshal.ReadByte(ptr, len) != 0) len++;
            if (len == 0) return "";
            byte[] buf = new byte[len];
            Marshal.Copy(ptr, buf, 0, len);
            return Encoding.UTF8.GetString(buf);
        }

        public static int Command(IntPtr ctx, params string[] args)
        {
            IntPtr[] ptrs = new IntPtr[args.Length + 1];
            try
            {
                for (int i = 0; i < args.Length; i++)
                {
                    byte[] bytes = Utf8(args[i]);
                    IntPtr p = Marshal.AllocHGlobal(bytes.Length);
                    Marshal.Copy(bytes, 0, p, bytes.Length);
                    ptrs[i] = p;
                }
                ptrs[args.Length] = IntPtr.Zero;
                return mpv_command(ctx, ptrs);
            }
            finally
            {
                for (int i = 0; i < args.Length; i++)
                {
                    if (ptrs[i] != IntPtr.Zero) Marshal.FreeHGlobal(ptrs[i]);
                }
            }
        }
    }

    internal static class Program
    {
        private static readonly object EmitLock = new object();
        private static StreamWriter stdoutWriter;

        private static readonly ConcurrentQueue<string> CmdQueue = new ConcurrentQueue<string>();

        private static IntPtr mpv = IntPtr.Zero;
        private static volatile bool running = true;

        private static int currentCommandGen = 0;
        private static int pendingPlayGen = 0;
        private static int activeFileGen = 0;
        private static bool hasActiveFile = false;
        private static bool startedSent = false;
        private static bool endedSent = false;
        private static bool desiredPaused = false;
        private static long seekingUntilMs = 0;
        private static readonly Stopwatch Clock = Stopwatch.StartNew();
        private static string lastMpvErrorLog = "";

        private static double currentVolume = 0.85;
        private static double currentRate = 1.0;
        private static bool eqEnabled = false;
        private static readonly double[] eqBandsDb = new double[5];
        private static readonly int[] EqFreqs = new int[] { 60, 230, 910, 4000, 14000 };

        [STAThread]
        private static int Main(string[] args)
        {
            UTF8Encoding utf8NoBom = new UTF8Encoding(false);
            stdoutWriter = new StreamWriter(Console.OpenStandardOutput(), utf8NoBom) { AutoFlush = true };
            try
            {
                Console.InputEncoding = utf8NoBom;
                Console.OutputEncoding = utf8NoBom;
            }
            catch { }

            string baseDir = AppDomain.CurrentDomain.BaseDirectory;
            if (!string.IsNullOrEmpty(baseDir))
            {
                NativeMpv.SetDllDirectory(baseDir);
            }

            try
            {
                mpv = NativeMpv.mpv_create();
                if (mpv == IntPtr.Zero)
                {
                    Emit("ERR|0|Failed to create libmpv instance");
                    return 1;
                }

                NativeMpv.mpv_set_option_string(mpv, NativeMpv.Utf8("vo"), NativeMpv.Utf8("null"));
                NativeMpv.mpv_set_option_string(mpv, NativeMpv.Utf8("vid"), NativeMpv.Utf8("no"));
                NativeMpv.mpv_set_option_string(mpv, NativeMpv.Utf8("video"), NativeMpv.Utf8("no"));
                NativeMpv.mpv_set_option_string(mpv, NativeMpv.Utf8("audio-display"), NativeMpv.Utf8("no"));
                NativeMpv.mpv_set_option_string(mpv, NativeMpv.Utf8("terminal"), NativeMpv.Utf8("no"));
                NativeMpv.mpv_set_option_string(mpv, NativeMpv.Utf8("msg-level"), NativeMpv.Utf8("all=error"));
                NativeMpv.mpv_set_option_string(mpv, NativeMpv.Utf8("idle"), NativeMpv.Utf8("yes"));
                NativeMpv.mpv_set_option_string(mpv, NativeMpv.Utf8("keep-open"), NativeMpv.Utf8("no"));
                NativeMpv.mpv_set_option_string(mpv, NativeMpv.Utf8("cache"), NativeMpv.Utf8("yes"));
                NativeMpv.mpv_set_option_string(mpv, NativeMpv.Utf8("demuxer-max-bytes"), NativeMpv.Utf8("32MiB"));
                NativeMpv.mpv_set_option_string(mpv, NativeMpv.Utf8("demuxer-readahead-secs"), NativeMpv.Utf8("30"));
                NativeMpv.mpv_set_option_string(mpv, NativeMpv.Utf8("tls-verify"), NativeMpv.Utf8("no"));
                NativeMpv.mpv_set_option_string(mpv, NativeMpv.Utf8("ytdl"), NativeMpv.Utf8("no"));

                string aoOverride = Environment.GetEnvironmentVariable("AURA_WIN_AO");
                if (!string.IsNullOrEmpty(aoOverride))
                {
                    NativeMpv.mpv_set_option_string(mpv, NativeMpv.Utf8("ao"), NativeMpv.Utf8(aoOverride));
                }

                int initErr = NativeMpv.mpv_initialize(mpv);
                if (initErr < 0)
                {
                    Emit("ERR|0|mpv_initialize failed: " + NativeMpv.PtrToUtf8(NativeMpv.mpv_error_string(initErr)));
                    NativeMpv.mpv_terminate_destroy(mpv);
                    return 1;
                }

                NativeMpv.mpv_request_log_messages(mpv, NativeMpv.Utf8("error"));

                double initVol = currentVolume * 100.0;
                NativeMpv.mpv_set_property(mpv, NativeMpv.Utf8("volume"), NativeMpv.MPV_FORMAT_DOUBLE, ref initVol);

                Thread stdinThread = new Thread(StdinLoop);
                stdinThread.IsBackground = true;
                stdinThread.Name = "aura-stdin";
                stdinThread.Start();

                RunEventLoop();
            }
            catch (Exception ex)
            {
                Emit("ERR|" + currentCommandGen + "|" + SanitizeErr(ex.Message));
                return 1;
            }
            finally
            {
                if (mpv != IntPtr.Zero)
                {
                    try { NativeMpv.mpv_terminate_destroy(mpv); } catch { }
                    mpv = IntPtr.Zero;
                }
            }

            return 0;
        }

        private static void StdinLoop()
        {
            try
            {
                using (StreamReader reader = new StreamReader(Console.OpenStandardInput(), new UTF8Encoding(false)))
                {
                    string line;
                    while (running && (line = reader.ReadLine()) != null)
                    {
                        if (line.Length == 0) continue;
                        CmdQueue.Enqueue(line);
                        if (mpv != IntPtr.Zero)
                        {
                            try { NativeMpv.mpv_wakeup(mpv); } catch { }
                        }
                    }
                }
            }
            catch { }
            finally
            {
                running = false;
                if (mpv != IntPtr.Zero)
                {
                    try { NativeMpv.mpv_wakeup(mpv); } catch { }
                }
            }
        }

        private static void RunEventLoop()
        {
            long lastPosEmitTick = 0;

            while (running)
            {
                ProcessQueuedCommands();
                if (!running) break;

                IntPtr evPtr = NativeMpv.mpv_wait_event(mpv, 0.20);
                if (evPtr != IntPtr.Zero)
                {
                    NativeMpv.MpvEvent ev = (NativeMpv.MpvEvent)Marshal.PtrToStructure(evPtr, typeof(NativeMpv.MpvEvent));
                    while (ev.event_id != NativeMpv.MPV_EVENT_NONE)
                    {
                        HandleMpvEvent(ev);
                        if (!running) break;
                        evPtr = NativeMpv.mpv_wait_event(mpv, 0.0);
                        if (evPtr == IntPtr.Zero) break;
                        ev = (NativeMpv.MpvEvent)Marshal.PtrToStructure(evPtr, typeof(NativeMpv.MpvEvent));
                    }
                }

                long now = Clock.ElapsedMilliseconds;
                if (hasActiveFile && (now - lastPosEmitTick) >= 220)
                {
                    lastPosEmitTick = now;
                    EmitPositionSnapshot();
                }
            }
        }

        private static void HandleMpvEvent(NativeMpv.MpvEvent ev)
        {
            switch (ev.event_id)
            {
                case NativeMpv.MPV_EVENT_SHUTDOWN:
                    running = false;
                    break;

                case NativeMpv.MPV_EVENT_LOG_MESSAGE:
                    if (ev.data != IntPtr.Zero)
                    {
                        NativeMpv.MpvEventLogMessage lm = (NativeMpv.MpvEventLogMessage)Marshal.PtrToStructure(
                            ev.data,
                            typeof(NativeMpv.MpvEventLogMessage)
                        );
                        string txt = NativeMpv.PtrToUtf8(lm.text).Trim();
                        if (!string.IsNullOrEmpty(txt))
                        {
                            lastMpvErrorLog = txt;
                        }
                    }
                    break;

                case NativeMpv.MPV_EVENT_START_FILE:
                    activeFileGen = pendingPlayGen;
                    hasActiveFile = true;
                    startedSent = false;
                    endedSent = false;
                    lastMpvErrorLog = "";
                    break;

                case NativeMpv.MPV_EVENT_FILE_LOADED:
                    if (activeFileGen == currentCommandGen)
                    {
                        seekingUntilMs = 0;
                        hasActiveFile = true;
                        NativeMpv.mpv_set_property_string(
                            mpv,
                            NativeMpv.Utf8("pause"),
                            NativeMpv.Utf8(desiredPaused ? "yes" : "no")
                        );
                        double vol = currentVolume * 100.0;
                        NativeMpv.mpv_set_property(mpv, NativeMpv.Utf8("volume"), NativeMpv.MPV_FORMAT_DOUBLE, ref vol);
                        double rate = currentRate;
                        NativeMpv.mpv_set_property(mpv, NativeMpv.Utf8("speed"), NativeMpv.MPV_FORMAT_DOUBLE, ref rate);
                        ApplyEqualizerToMpv();
                        if (!startedSent)
                        {
                            startedSent = true;
                            Emit("STARTED|" + activeFileGen.ToString(CultureInfo.InvariantCulture));
                        }
                        EmitPositionSnapshot();
                    }
                    break;

                case NativeMpv.MPV_EVENT_PLAYBACK_RESTART:
                    seekingUntilMs = 0;
                    if (hasActiveFile && activeFileGen == currentCommandGen)
                    {
                        EmitPositionSnapshot();
                    }
                    break;

                case NativeMpv.MPV_EVENT_END_FILE:
                    hasActiveFile = false;
                    seekingUntilMs = 0;
                    if (ev.data != IntPtr.Zero && activeFileGen == currentCommandGen)
                    {
                        NativeMpv.MpvEventEndFile endData = (NativeMpv.MpvEventEndFile)Marshal.PtrToStructure(
                            ev.data,
                            typeof(NativeMpv.MpvEventEndFile)
                        );
                        if (endData.reason == NativeMpv.MPV_END_FILE_REASON_EOF)
                        {
                            if (!endedSent)
                            {
                                endedSent = true;
                                Emit("ENDED|" + activeFileGen.ToString(CultureInfo.InvariantCulture));
                            }
                        }
                        else if (endData.reason == NativeMpv.MPV_END_FILE_REASON_ERROR)
                        {
                            string errMsg = endData.error < 0
                                ? NativeMpv.PtrToUtf8(NativeMpv.mpv_error_string(endData.error))
                                : "playback_failed";
                            if (!string.IsNullOrEmpty(lastMpvErrorLog))
                            {
                                errMsg = errMsg + ": " + lastMpvErrorLog;
                            }
                            Emit("ERR|" + activeFileGen.ToString(CultureInfo.InvariantCulture) + "|" + SanitizeErr(errMsg));
                        }
                    }
                    break;
            }
        }

        private static void ProcessQueuedCommands()
        {
            string cmd;
            while (CmdQueue.TryDequeue(out cmd))
            {
                if (cmd == "QUIT")
                {
                    running = false;
                    NativeMpv.Command(mpv, "quit");
                    return;
                }
                else if (cmd == "PAUSE")
                {
                    desiredPaused = true;
                    NativeMpv.mpv_set_property_string(mpv, NativeMpv.Utf8("pause"), NativeMpv.Utf8("yes"));
                    EmitPositionSnapshot();
                }
                else if (cmd == "RESUME")
                {
                    desiredPaused = false;
                    NativeMpv.mpv_set_property_string(mpv, NativeMpv.Utf8("pause"), NativeMpv.Utf8("no"));
                    double rate = currentRate;
                    NativeMpv.mpv_set_property(mpv, NativeMpv.Utf8("speed"), NativeMpv.MPV_FORMAT_DOUBLE, ref rate);
                    EmitPositionSnapshot();
                }
                else if (cmd == "STOP")
                {
                    currentCommandGen++;
                    hasActiveFile = false;
                    startedSent = false;
                    endedSent = false;
                    seekingUntilMs = 0;
                    NativeMpv.Command(mpv, "stop");
                }
                else if (cmd.StartsWith("SEEK|", StringComparison.Ordinal))
                {
                    double sec;
                    if (double.TryParse(cmd.Substring(5), NumberStyles.Float, CultureInfo.InvariantCulture, out sec))
                    {
                        if (sec < 0.0) sec = 0.0;
                        seekingUntilMs = Clock.ElapsedMilliseconds + 450;
                        NativeMpv.Command(mpv, "seek", sec.ToString("F3", CultureInfo.InvariantCulture), "absolute");
                    }
                }
                else if (cmd.StartsWith("VOL|", StringComparison.Ordinal))
                {
                    double vol;
                    if (double.TryParse(cmd.Substring(4), NumberStyles.Float, CultureInfo.InvariantCulture, out vol))
                    {
                        currentVolume = Math.Max(0.0, Math.Min(1.0, vol));
                        double mpvVol = currentVolume * 100.0;
                        NativeMpv.mpv_set_property(mpv, NativeMpv.Utf8("volume"), NativeMpv.MPV_FORMAT_DOUBLE, ref mpvVol);
                    }
                }
                else if (cmd.StartsWith("RATE|", StringComparison.Ordinal))
                {
                    double spd;
                    if (double.TryParse(cmd.Substring(5), NumberStyles.Float, CultureInfo.InvariantCulture, out spd))
                    {
                        currentRate = Math.Max(0.5, Math.Min(2.0, spd));
                        double rate = currentRate;
                        NativeMpv.mpv_set_property(mpv, NativeMpv.Utf8("speed"), NativeMpv.MPV_FORMAT_DOUBLE, ref rate);
                    }
                }
                else if (cmd.StartsWith("EQ|", StringComparison.Ordinal))
                {
                    string[] parts = cmd.Split('|');
                    if (parts.Length >= 7)
                    {
                        eqEnabled = parts[1] == "1";
                        for (int i = 0; i < 5; i++)
                        {
                            double g;
                            if (double.TryParse(parts[2 + i], NumberStyles.Float, CultureInfo.InvariantCulture, out g))
                            {
                                eqBandsDb[i] = Math.Max(-12.0, Math.Min(12.0, g));
                            }
                        }
                        ApplyEqualizerToMpv();
                    }
                }
                else if (cmd.StartsWith("PLAY|", StringComparison.Ordinal))
                {
                    HandlePlayCommand(cmd);
                }
            }
        }

        private static void HandlePlayCommand(string cmd)
        {
            string[] parts = cmd.Split(new char[] { '|' }, 7);
            int gen;
            string urlStr;
            string ua;
            string title = "";

            if (parts.Length >= 7 && int.TryParse(parts[1], NumberStyles.Integer, CultureInfo.InvariantCulture, out gen))
            {
                urlStr = parts[2];
                ua = parts[3];
                title = parts[4];
            }
            else if (parts.Length >= 2)
            {
                gen = currentCommandGen + 1;
                urlStr = parts[1];
                ua = parts.Length > 2 ? parts[2] : "";
                title = parts.Length > 3 ? parts[3] : "";
            }
            else
            {
                return;
            }

            if (string.IsNullOrEmpty(urlStr)) return;

            string resolvedPath = urlStr;
            if (resolvedPath.StartsWith("file:", StringComparison.OrdinalIgnoreCase))
            {
                try
                {
                    resolvedPath = new Uri(resolvedPath).LocalPath;
                }
                catch { }
            }

            currentCommandGen = gen;
            pendingPlayGen = gen;
            desiredPaused = false;
            startedSent = false;
            endedSent = false;
            seekingUntilMs = 0;

            if (!string.IsNullOrEmpty(ua))
            {
                NativeMpv.mpv_set_property_string(mpv, NativeMpv.Utf8("user-agent"), NativeMpv.Utf8(ua));
            }
            else
            {
                NativeMpv.mpv_set_property_string(mpv, NativeMpv.Utf8("user-agent"), NativeMpv.Utf8("Mozilla/5.0"));
            }

            if (!string.IsNullOrEmpty(title))
            {
                NativeMpv.mpv_set_property_string(mpv, NativeMpv.Utf8("force-media-title"), NativeMpv.Utf8(title));
            }

            NativeMpv.mpv_set_property_string(mpv, NativeMpv.Utf8("pause"), NativeMpv.Utf8("no"));
            double vol = currentVolume * 100.0;
            NativeMpv.mpv_set_property(mpv, NativeMpv.Utf8("volume"), NativeMpv.MPV_FORMAT_DOUBLE, ref vol);
            double rate = currentRate;
            NativeMpv.mpv_set_property(mpv, NativeMpv.Utf8("speed"), NativeMpv.MPV_FORMAT_DOUBLE, ref rate);
            ApplyEqualizerToMpv();

            int rc = NativeMpv.Command(mpv, "loadfile", resolvedPath, "replace");
            if (rc < 0)
            {
                string errMsg = NativeMpv.PtrToUtf8(NativeMpv.mpv_error_string(rc));
                Emit("ERR|" + gen.ToString(CultureInfo.InvariantCulture) + "|" + SanitizeErr(errMsg));
            }
        }

        private static void ApplyEqualizerToMpv()
        {
            if (mpv == IntPtr.Zero) return;
            if (!eqEnabled)
            {
                NativeMpv.mpv_set_property_string(mpv, NativeMpv.Utf8("af"), NativeMpv.Utf8(""));
                return;
            }

            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 5; i++)
            {
                double gain = eqBandsDb[i];
                if (Math.Abs(gain) < 0.05) continue;
                if (sb.Length > 0) sb.Append(",");
                double q = (i == 0 || i == 4) ? 0.9 : 1.2;
                sb.AppendFormat(
                    CultureInfo.InvariantCulture,
                    "equalizer=f={0}:t=q:w={1:F2}:g={2:F2}",
                    EqFreqs[i],
                    q,
                    gain
                );
            }

            string afValue = sb.Length > 0 ? ("lavfi=[" + sb.ToString() + "]") : "";
            NativeMpv.mpv_set_property_string(mpv, NativeMpv.Utf8("af"), NativeMpv.Utf8(afValue));
        }

        private static void EmitPositionSnapshot()
        {
            if (!hasActiveFile || activeFileGen != currentCommandGen) return;
            long now = Clock.ElapsedMilliseconds;
            if (seekingUntilMs > 0 && now < seekingUntilMs) return;

            double pos = 0.0;
            double dur = 0.0;
            int pauseFlag = 0;
            int cachePauseFlag = 0;

            if (NativeMpv.mpv_get_property(mpv, NativeMpv.Utf8("time-pos"), NativeMpv.MPV_FORMAT_DOUBLE, out pos) < 0 || double.IsNaN(pos) || pos < 0.0)
            {
                pos = 0.0;
            }
            if (NativeMpv.mpv_get_property(mpv, NativeMpv.Utf8("duration"), NativeMpv.MPV_FORMAT_DOUBLE, out dur) < 0 || double.IsNaN(dur) || dur < 0.0)
            {
                dur = 0.0;
            }
            NativeMpv.mpv_get_property(mpv, NativeMpv.Utf8("pause"), NativeMpv.MPV_FORMAT_FLAG, out pauseFlag);
            NativeMpv.mpv_get_property(mpv, NativeMpv.Utf8("paused-for-cache"), NativeMpv.MPV_FORMAT_FLAG, out cachePauseFlag);

            int playingFlag = (pauseFlag == 0 && !desiredPaused && cachePauseFlag == 0) ? 1 : 0;
            int bufferingFlag = (cachePauseFlag != 0 || !startedSent) ? 1 : 0;

            Emit(string.Format(
                CultureInfo.InvariantCulture,
                "POS|{0}|{1:F2}|{2:F2}|{3}|{4}",
                activeFileGen,
                pos,
                dur,
                playingFlag,
                bufferingFlag
            ));
        }

        private static string SanitizeErr(string msg)
        {
            if (string.IsNullOrEmpty(msg)) return "playback_error";
            return msg.Replace('\r', ' ').Replace('\n', ' ').Replace('|', ' ').Trim();
        }

        private static void Emit(string text)
        {
            lock (EmitLock)
            {
                try
                {
                    stdoutWriter.WriteLine(text);
                }
                catch { }
            }
        }
    }
}
