// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.core;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.OutputStream;
import java.lang.ref.WeakReference;
import java.nio.file.NoSuchFileException;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import javax.sound.sampled.UnsupportedAudioFileException;

import de.mossgrabers.convertwithmoss.core.algorithm.AudioSampleReducer;
import de.mossgrabers.convertwithmoss.core.algorithm.KeySwitchSplitter;
import de.mossgrabers.convertwithmoss.core.algorithm.LoopClickDetector;
import de.mossgrabers.convertwithmoss.core.algorithm.LoopUnroller;
import de.mossgrabers.convertwithmoss.core.algorithm.LoopZeroSnapper;
import de.mossgrabers.convertwithmoss.core.algorithm.MultiSampleReducer;
import de.mossgrabers.convertwithmoss.core.algorithm.PitchDetector;
import de.mossgrabers.convertwithmoss.core.creator.ICreator;
import de.mossgrabers.convertwithmoss.core.detector.IDetector;
import de.mossgrabers.convertwithmoss.core.model.IAudioMetadata;
import de.mossgrabers.convertwithmoss.core.model.IEnvelope;
import de.mossgrabers.convertwithmoss.core.model.IGroup;
import de.mossgrabers.convertwithmoss.core.model.IMetadata;
import de.mossgrabers.convertwithmoss.core.model.ISampleData;
import de.mossgrabers.convertwithmoss.core.model.ISampleLoop;
import de.mossgrabers.convertwithmoss.core.model.ISampleZone;
import de.mossgrabers.convertwithmoss.core.model.implementation.DefaultEnvelope;
import de.mossgrabers.convertwithmoss.core.settings.ICoreTaskSettings;
import de.mossgrabers.convertwithmoss.file.wav.WaveFile;
import de.mossgrabers.convertwithmoss.format.TagDetector;
import de.mossgrabers.convertwithmoss.format.ableton.AbletonCreator;
import de.mossgrabers.convertwithmoss.format.ableton.AbletonDetector;
import de.mossgrabers.convertwithmoss.format.akai.akp.AkpCreator;
import de.mossgrabers.convertwithmoss.format.akai.akp.AkpDetector;
import de.mossgrabers.convertwithmoss.format.akai.mesa.AkaiMesaDetector;
import de.mossgrabers.convertwithmoss.format.akai.mpc.MPCKeygroupCreator;
import de.mossgrabers.convertwithmoss.format.akai.mpc.MPCModernDetector;
import de.mossgrabers.convertwithmoss.format.akai.mpc1000.AkaiMPC1000Detector;
import de.mossgrabers.convertwithmoss.format.akai.mpc2000.AkaiMPC2000Detector;
import de.mossgrabers.convertwithmoss.format.akai.mpc5000.AkaiMPC5000Creator;
import de.mossgrabers.convertwithmoss.format.akai.mpc5000.AkaiMPC5000Detector;
import de.mossgrabers.convertwithmoss.format.akai.mpc60.AkaiMPC60Detector;
import de.mossgrabers.convertwithmoss.format.akai.s1000.AkaiS1000Creator;
import de.mossgrabers.convertwithmoss.format.akai.s1000.AkaiS1000Detector;
import de.mossgrabers.convertwithmoss.format.akai.s700.AkaiS700Detector;
import de.mossgrabers.convertwithmoss.format.akai.s900.AkaiS900Detector;
import de.mossgrabers.convertwithmoss.format.all.AllDetector;
import de.mossgrabers.convertwithmoss.format.bitwig.BitwigMultisampleCreator;
import de.mossgrabers.convertwithmoss.format.bitwig.BitwigMultisampleDetector;
import de.mossgrabers.convertwithmoss.format.bitwig.BitwigPresetCreator;
import de.mossgrabers.convertwithmoss.format.bitwig.BitwigPresetDetector;
import de.mossgrabers.convertwithmoss.format.bliss.BlissCreator;
import de.mossgrabers.convertwithmoss.format.bliss.BlissDetector;
import de.mossgrabers.convertwithmoss.format.casio.CasioFZCreator;
import de.mossgrabers.convertwithmoss.format.casio.CasioFZDetector;
import de.mossgrabers.convertwithmoss.format.cmi3.FairlightCmi3Creator;
import de.mossgrabers.convertwithmoss.format.cmi3.FairlightCmi3Detector;
import de.mossgrabers.convertwithmoss.format.decentsampler.DecentSamplerCreator;
import de.mossgrabers.convertwithmoss.format.decentsampler.DecentSamplerDetector;
import de.mossgrabers.convertwithmoss.format.directwave.DirectWaveCreator;
import de.mossgrabers.convertwithmoss.format.directwave.DirectWaveDetector;
import de.mossgrabers.convertwithmoss.format.disting.DistingExCreator;
import de.mossgrabers.convertwithmoss.format.disting.DistingExDetector;
import de.mossgrabers.convertwithmoss.format.dls.DlsDetector;
import de.mossgrabers.convertwithmoss.format.dream.Dream94bDetector;
import de.mossgrabers.convertwithmoss.format.elektron.TonverkMultiCreator;
import de.mossgrabers.convertwithmoss.format.elektron.TonverkMultiDetector;
import de.mossgrabers.convertwithmoss.format.elektron.TonverkPresetCreator;
import de.mossgrabers.convertwithmoss.format.elektron.TonverkPresetDetector;
import de.mossgrabers.convertwithmoss.format.emu.emax.EmaxCreator;
import de.mossgrabers.convertwithmoss.format.emu.emax.EmaxDetector;
import de.mossgrabers.convertwithmoss.format.emu.emulator1.Emulator1Creator;
import de.mossgrabers.convertwithmoss.format.emu.emulator1.Emulator1Detector;
import de.mossgrabers.convertwithmoss.format.emu.emulator2.Emulator2Creator;
import de.mossgrabers.convertwithmoss.format.emu.emulator2.Emulator2Detector;
import de.mossgrabers.convertwithmoss.format.emu.emulator3.Emulator3Creator;
import de.mossgrabers.convertwithmoss.format.emu.emulator3.Emulator3Detector;
import de.mossgrabers.convertwithmoss.format.emu.emulator4.Emulator4Creator;
import de.mossgrabers.convertwithmoss.format.emu.emulator4.Emulator4Detector;
import de.mossgrabers.convertwithmoss.format.emu.emulatorx.EmulatorXCreator;
import de.mossgrabers.convertwithmoss.format.emu.emulatorx.EmulatorXDetector;
import de.mossgrabers.convertwithmoss.format.ensoniq.epsasr.EnsoniqEpsAsrDetector;
import de.mossgrabers.convertwithmoss.format.ensoniq.mirage.MirageDetector;
import de.mossgrabers.convertwithmoss.format.exs.EXS24Creator;
import de.mossgrabers.convertwithmoss.format.exs.EXS24Detector;
import de.mossgrabers.convertwithmoss.format.gig.GigCreator;
import de.mossgrabers.convertwithmoss.format.gig.GigDetector;
import de.mossgrabers.convertwithmoss.format.groovesynthesis.ThirdWaveCreator;
import de.mossgrabers.convertwithmoss.format.groovesynthesis.ThirdWaveDetector;
import de.mossgrabers.convertwithmoss.format.isla.s2400.S2400Creator;
import de.mossgrabers.convertwithmoss.format.isla.s2400.S2400Detector;
import de.mossgrabers.convertwithmoss.format.kmp.KMPCreator;
import de.mossgrabers.convertwithmoss.format.kmp.KMPDetector;
import de.mossgrabers.convertwithmoss.format.korg.dss1.DSS1Detector;
import de.mossgrabers.convertwithmoss.format.korgmultisample.KorgmultisampleCreator;
import de.mossgrabers.convertwithmoss.format.korgmultisample.KorgmultisampleDetector;
import de.mossgrabers.convertwithmoss.format.kurzweil.KurzweilCreator;
import de.mossgrabers.convertwithmoss.format.kurzweil.KurzweilDetector;
import de.mossgrabers.convertwithmoss.format.kurzweil.pc3.PC3Creator;
import de.mossgrabers.convertwithmoss.format.kurzweil.pc3.PC3Detector;
import de.mossgrabers.convertwithmoss.format.music1010.bento.BentoCreator;
import de.mossgrabers.convertwithmoss.format.music1010.bento.BentoDetector;
import de.mossgrabers.convertwithmoss.format.music1010.blackbox.Music1010Creator;
import de.mossgrabers.convertwithmoss.format.music1010.blackbox.Music1010Detector;
import de.mossgrabers.convertwithmoss.format.ni.battery.BatteryCreator;
import de.mossgrabers.convertwithmoss.format.ni.battery.BatteryDetector;
import de.mossgrabers.convertwithmoss.format.ni.kontakt.KontaktCreator;
import de.mossgrabers.convertwithmoss.format.ni.kontakt.KontaktDetector;
import de.mossgrabers.convertwithmoss.format.ni.maschine.MaschineCreator;
import de.mossgrabers.convertwithmoss.format.ni.maschine.MaschineDetector;
import de.mossgrabers.convertwithmoss.format.omnisphere.OmnisphereCreator;
import de.mossgrabers.convertwithmoss.format.omnisphere.OmnisphereDetector;
import de.mossgrabers.convertwithmoss.format.polyend.PolyendTrackerCreator;
import de.mossgrabers.convertwithmoss.format.polyend.PolyendTrackerDetector;
import de.mossgrabers.convertwithmoss.format.reaper.ReaperCreator;
import de.mossgrabers.convertwithmoss.format.reaper.ReaperDetector;
import de.mossgrabers.convertwithmoss.format.renoise.RenoiseCreator;
import de.mossgrabers.convertwithmoss.format.renoise.RenoiseDetector;
import de.mossgrabers.convertwithmoss.format.roland.mc707.MC707Creator;
import de.mossgrabers.convertwithmoss.format.roland.mc707.MC707Detector;
import de.mossgrabers.convertwithmoss.format.roland.mv8000.MV8000Creator;
import de.mossgrabers.convertwithmoss.format.roland.mv8000.MV8000Detector;
import de.mossgrabers.convertwithmoss.format.roland.s1xx.S1xxDetector;
import de.mossgrabers.convertwithmoss.format.roland.s5xx.S5xxDetector;
import de.mossgrabers.convertwithmoss.format.roland.s7xx.S770Creator;
import de.mossgrabers.convertwithmoss.format.roland.s7xx.S770Detector;
import de.mossgrabers.convertwithmoss.format.roland.sp404mk2.SP404Mk2Creator;
import de.mossgrabers.convertwithmoss.format.roland.sp404mk2.SP404Mk2Detector;
import de.mossgrabers.convertwithmoss.format.roland.zencore.ZenCoreCreator;
import de.mossgrabers.convertwithmoss.format.roland.zencore.ZenCoreDetector;
import de.mossgrabers.convertwithmoss.format.samplefile.SampleFileDetector;
import de.mossgrabers.convertwithmoss.format.sequential.prophetx.ProphetXCreator;
import de.mossgrabers.convertwithmoss.format.sequential.prophetx.ProphetXDetector;
import de.mossgrabers.convertwithmoss.format.sf2.Sf1Detector;
import de.mossgrabers.convertwithmoss.format.sf2.Sf2Creator;
import de.mossgrabers.convertwithmoss.format.sf2.Sf2Detector;
import de.mossgrabers.convertwithmoss.format.sfz.SfzCreator;
import de.mossgrabers.convertwithmoss.format.sfz.SfzDetector;
import de.mossgrabers.convertwithmoss.format.soundbox.SoundboxCreator;
import de.mossgrabers.convertwithmoss.format.soundbox.SoundboxDetector;
import de.mossgrabers.convertwithmoss.format.sxt.SxtCreator;
import de.mossgrabers.convertwithmoss.format.sxt.SxtDetector;
import de.mossgrabers.convertwithmoss.format.synclavier.SynclavierRegenCreator;
import de.mossgrabers.convertwithmoss.format.synclavier.SynclavierRegenDetector;
import de.mossgrabers.convertwithmoss.format.synclavier.SynclavierVCreator;
import de.mossgrabers.convertwithmoss.format.synclavier.SynclavierVDetector;
import de.mossgrabers.convertwithmoss.format.synthstrom.DelugeCreator;
import de.mossgrabers.convertwithmoss.format.synthstrom.DelugeDetector;
import de.mossgrabers.convertwithmoss.format.tal.TALSamplerCreator;
import de.mossgrabers.convertwithmoss.format.tal.TALSamplerDetector;
import de.mossgrabers.convertwithmoss.format.teenage.opxy.OpXyCreator;
import de.mossgrabers.convertwithmoss.format.teenage.opxy.OpXyDetector;
import de.mossgrabers.convertwithmoss.format.tx16wx.TX16WxCreator;
import de.mossgrabers.convertwithmoss.format.tx16wx.TX16WxDetector;
import de.mossgrabers.convertwithmoss.format.waldorf.qpat.WaldorfQpatCreator;
import de.mossgrabers.convertwithmoss.format.waldorf.qpat.WaldorfQpatDetector;
import de.mossgrabers.convertwithmoss.format.wav.WavCreator;
import de.mossgrabers.convertwithmoss.format.wav.WavFileSampleData;
import de.mossgrabers.convertwithmoss.format.yamaha.aseries.ASeriesCreator;
import de.mossgrabers.convertwithmoss.format.yamaha.aseries.ASeriesDetector;
import de.mossgrabers.convertwithmoss.format.yamaha.ex5.Ex5Creator;
import de.mossgrabers.convertwithmoss.format.yamaha.ex5.Ex5Detector;
import de.mossgrabers.convertwithmoss.format.yamaha.su700.Su700Detector;
import de.mossgrabers.convertwithmoss.format.yamaha.ysfc.YamahaYsfcCreator;
import de.mossgrabers.convertwithmoss.format.yamaha.ysfc.YamahaYsfcDetector;
import de.mossgrabers.tools.ui.Functions;


/**
 * The back-end for the conversion process.
 *
 * @author Jürgen Moßgraber
 */
public class ConverterBackend
{
    private static final String                                 IDS_NOTIFY_ANALYZE_OK       = "IDS_NOTIFY_ANALYZE_OK";
    private static final String                                 IDS_NOTIFY_SAVE_FAILED      = "IDS_NOTIFY_SAVE_FAILED";

    /** The MIDI note at the middle of the keyboard. */
    private static final int                                    MIDDLE_KEY                  = 60;
    /** The largest fixed transposition which the processing options offer, in semitones. */
    private static final int                                    MAXIMUM_TRANSPOSE           = 24;
    /** Samples which sound at least this many semitones from their root keys are reported. */
    private static final double                                 MINIMUM_PITCH_OFFSET        = 0.5;
    private static final String []                              NOTE_NAMES                  =
    {
        "C",
        "C#",
        "D",
        "D#",
        "E",
        "F",
        "F#",
        "G",
        "G#",
        "A",
        "A#",
        "B"
    };

    protected INotifier                                         notifier;
    protected final List<IDetector<?>>                          detectors;
    protected final List<ICreator<?>>                           creators;

    private IDetector<?>                                        detector;
    private ICreator<?>                                         creator;
    private DetectSettings                                      detectionSettings;
    private boolean                                             onlyAnalyse;
    private boolean                                             onlyContents;
    private int                                                 indexInFile;
    private File                                                currentSourceFile;

    private final List<IMultisampleSource>                      collectedPresetSources      = new ArrayList<> ();
    private final List<IPerformanceSource>                      collectedPerformanceSources = new ArrayList<> ();
    private final List<ContentsEntry>                           contentsEntries             = new ArrayList<> ();
    /** The names of the presets which were created in each destination folder during a run. */
    private final Map<File, Set<String>>                        createdPresetNames          = new HashMap<> ();
    /** The processed samples, identical ones are shared between all multi-samples. */
    private final Map<String, WeakReference<WavFileSampleData>> processedSampleData         = new HashMap<> ();


    /**
     * Constructor.
     *
     * @param notifier The notifier for log-feedback
     */
    public ConverterBackend (final INotifier notifier)
    {
        this.notifier = notifier;

        // Workaround for attribute limit of 200 which e.g. causes issues with TAL Sampler format
        System.setProperty ("jdk.xml.elementAttributeLimit", "1000");

        this.detectors = new ArrayList<> ();
        this.detectors.add (new BentoDetector (notifier));
        this.detectors.add (new Music1010Detector (notifier));
        this.detectors.add (new AbletonDetector (notifier));
        this.detectors.add (new AkpDetector (notifier));
        this.detectors.add (new AkaiMesaDetector (notifier));
        this.detectors.add (new AkaiMPC60Detector (notifier));
        this.detectors.add (new AkaiMPC1000Detector (notifier));
        this.detectors.add (new AkaiMPC2000Detector (notifier));
        this.detectors.add (new AkaiMPC5000Detector (notifier));
        this.detectors.add (new MPCModernDetector (notifier));
        this.detectors.add (new AkaiS700Detector (notifier));
        this.detectors.add (new AkaiS900Detector (notifier));
        this.detectors.add (new AkaiS1000Detector (notifier));
        this.detectors.add (new SynclavierVDetector (notifier));
        this.detectors.add (new SoundboxDetector (notifier));
        this.detectors.add (new BitwigMultisampleDetector (notifier));
        this.detectors.add (new BitwigPresetDetector (notifier));
        this.detectors.add (new BlissDetector (notifier));
        this.detectors.add (new CasioFZDetector (notifier));
        this.detectors.add (new ReaperDetector (notifier));
        this.detectors.add (new TX16WxDetector (notifier));
        this.detectors.add (new DecentSamplerDetector (notifier));
        this.detectors.add (new DlsDetector (notifier));
        this.detectors.add (new Dream94bDetector (notifier));
        this.detectors.add (new EmaxDetector (notifier));
        this.detectors.add (new Emulator1Detector (notifier));
        this.detectors.add (new Emulator2Detector (notifier));
        this.detectors.add (new Emulator3Detector (notifier));
        this.detectors.add (new Emulator4Detector (notifier));
        this.detectors.add (new EmulatorXDetector (notifier));
        this.detectors.add (new TonverkMultiDetector (notifier));
        this.detectors.add (new TonverkPresetDetector (notifier));
        this.detectors.add (new EnsoniqEpsAsrDetector (notifier));
        this.detectors.add (new MirageDetector (notifier));
        this.detectors.add (new DistingExDetector (notifier));
        this.detectors.add (new FairlightCmi3Detector (notifier));
        this.detectors.add (new GigDetector (notifier));
        this.detectors.add (new DirectWaveDetector (notifier));
        this.detectors.add (new ThirdWaveDetector (notifier));
        this.detectors.add (new S2400Detector (notifier));
        this.detectors.add (new DSS1Detector (notifier));
        this.detectors.add (new KMPDetector (notifier));
        this.detectors.add (new KorgmultisampleDetector (notifier));
        this.detectors.add (new KurzweilDetector (notifier));
        this.detectors.add (new PC3Detector (notifier));
        this.detectors.add (new EXS24Detector (notifier));
        this.detectors.add (new BatteryDetector (notifier));
        this.detectors.add (new KontaktDetector (notifier));
        this.detectors.add (new MaschineDetector (notifier));
        this.detectors.add (new PolyendTrackerDetector (notifier));
        this.detectors.add (new RenoiseDetector (notifier));
        this.detectors.add (new MC707Detector (notifier));
        this.detectors.add (new MV8000Detector (notifier));
        this.detectors.add (new S1xxDetector (notifier));
        this.detectors.add (new S5xxDetector (notifier));
        this.detectors.add (new S770Detector (notifier));
        this.detectors.add (new SP404Mk2Detector (notifier));
        this.detectors.add (new ZenCoreDetector (notifier));
        this.detectors.add (new SxtDetector (notifier));
        this.detectors.add (new SampleFileDetector (notifier));
        this.detectors.add (new ProphetXDetector (notifier));
        this.detectors.add (new SfzDetector (notifier));
        this.detectors.add (new Sf1Detector (notifier));
        this.detectors.add (new Sf2Detector (notifier));
        this.detectors.add (new OmnisphereDetector (notifier));
        this.detectors.add (new SynclavierRegenDetector (notifier));
        this.detectors.add (new DelugeDetector (notifier));
        this.detectors.add (new OpXyDetector (notifier));
        this.detectors.add (new TALSamplerDetector (notifier));
        this.detectors.add (new WaldorfQpatDetector (notifier));
        this.detectors.add (new ASeriesDetector (notifier));
        this.detectors.add (new Ex5Detector (notifier));
        this.detectors.add (new Su700Detector (notifier));
        this.detectors.add (new YamahaYsfcDetector (notifier));
        // Uses all other detectors including their settings
        this.detectors.add (0, new AllDetector (notifier, List.copyOf (this.detectors)));

        this.creators = new ArrayList<> ();
        this.creators.add (new BentoCreator (notifier));
        this.creators.add (new Music1010Creator (notifier));
        this.creators.add (new AbletonCreator (notifier));
        this.creators.add (new AkaiS1000Creator (notifier));
        this.creators.add (new AkpCreator (notifier));
        this.creators.add (new MPCKeygroupCreator (notifier));
        this.creators.add (new AkaiMPC5000Creator (notifier));
        this.creators.add (new SynclavierVCreator (notifier));
        this.creators.add (new SoundboxCreator (notifier));
        this.creators.add (new BitwigMultisampleCreator (notifier));
        this.creators.add (new BitwigPresetCreator (notifier));
        this.creators.add (new BlissCreator (notifier));
        this.creators.add (new CasioFZCreator (notifier));
        this.creators.add (new ReaperCreator (notifier));
        this.creators.add (new TX16WxCreator (notifier));
        this.creators.add (new DecentSamplerCreator (notifier));
        this.creators.add (new Emulator1Creator (notifier));
        this.creators.add (new Emulator2Creator (notifier));
        this.creators.add (new EmaxCreator (notifier));
        this.creators.add (new Emulator3Creator (notifier));
        this.creators.add (new Emulator4Creator (notifier));
        this.creators.add (new EmulatorXCreator (notifier));
        this.creators.add (new TonverkMultiCreator (notifier));
        this.creators.add (new TonverkPresetCreator (notifier));
        this.creators.add (new FairlightCmi3Creator (notifier));
        this.creators.add (new DistingExCreator (notifier));
        this.creators.add (new GigCreator (notifier));
        this.creators.add (new DirectWaveCreator (notifier));
        this.creators.add (new ThirdWaveCreator (notifier));
        this.creators.add (new S2400Creator (notifier));
        this.creators.add (new KMPCreator (notifier));
        this.creators.add (new KorgmultisampleCreator (notifier));
        this.creators.add (new KurzweilCreator (notifier));
        this.creators.add (new PC3Creator (notifier));
        this.creators.add (new EXS24Creator (notifier));
        this.creators.add (new BatteryCreator (notifier));
        this.creators.add (new KontaktCreator (notifier));
        this.creators.add (new MaschineCreator (notifier));
        this.creators.add (new PolyendTrackerCreator (notifier));
        this.creators.add (new RenoiseCreator (notifier));
        this.creators.add (new MC707Creator (notifier));
        this.creators.add (new MV8000Creator (notifier));
        this.creators.add (new S770Creator (notifier));
        this.creators.add (new SP404Mk2Creator (notifier));
        this.creators.add (new ZenCoreCreator (notifier));
        this.creators.add (new SxtCreator (notifier));
        this.creators.add (new WavCreator (notifier));
        this.creators.add (new ProphetXCreator (notifier));
        this.creators.add (new SfzCreator (notifier));
        this.creators.add (new Sf2Creator (notifier));
        this.creators.add (new OmnisphereCreator (notifier));
        this.creators.add (new SynclavierRegenCreator (notifier));
        this.creators.add (new DelugeCreator (notifier));
        this.creators.add (new OpXyCreator (notifier));
        this.creators.add (new TALSamplerCreator (notifier));
        this.creators.add (new WaldorfQpatCreator (notifier));
        this.creators.add (new ASeriesCreator (notifier));
        this.creators.add (new Ex5Creator (notifier));
        this.creators.add (new YamahaYsfcCreator (notifier));
    }


    /**
     * Get all detectors.
     *
     * @return The detectors
     */
    public List<IDetector<? extends ICoreTaskSettings>> getDetectors ()
    {
        return this.detectors;
    }


    /**
     * Get all creators.
     *
     * @return The creators
     */
    public List<ICreator<? extends ICoreTaskSettings>> getCreators ()
    {
        return this.creators;
    }


    /**
     * Start the detection.
     *
     * @param detector The file detector
     * @param creator The file creator
     * @param detectionSettings The settings for the detection process
     * @param detectPerformances If true, performances are detected otherwise presets
     * @param onlyAnalyse True, if no files should be created
     */
    public void detect (final IDetector<?> detector, final ICreator<?> creator, final DetectSettings detectionSettings, final boolean detectPerformances, final boolean onlyAnalyse)
    {
        this.detect (detector, creator, detectionSettings, detectPerformances, onlyAnalyse, false);
    }


    /**
     * Detect all sources of the source folder but do not convert anything. Only the information to
     * display and to identify each source is collected, which can be retrieved afterwards with
     * {@link #getContentsEntries()}. This is the first step of converting only specific sources of
     * e.g. a disk image which contains several banks.
     *
     * @param detector The file detector
     * @param detectionSettings The settings for the detection process
     * @param detectPerformances If true, performances are detected otherwise presets
     */
    public void detectContents (final IDetector<?> detector, final DetectSettings detectionSettings, final boolean detectPerformances)
    {
        this.detect (detector, null, detectionSettings, detectPerformances, true, true);
    }


    private void detect (final IDetector<?> detector, final ICreator<?> creator, final DetectSettings detectionSettings, final boolean detectPerformances, final boolean onlyAnalyse, final boolean onlyContents)
    {
        this.detector = detector;
        this.creator = creator;
        this.detectionSettings = detectionSettings;
        this.onlyAnalyse = onlyAnalyse;
        this.onlyContents = onlyContents;
        this.indexInFile = 0;
        this.currentSourceFile = null;

        this.collectedPresetSources.clear ();
        this.collectedPerformanceSources.clear ();
        this.contentsEntries.clear ();
        this.createdPresetNames.clear ();
        this.processedSampleData.clear ();

        this.notifier.log ("TITLE");
        if (this.onlyContents)
            this.notifier.log ("IDS_NOTIFY_DETECTING_CONTENTS", detector.getName ());
        else if (this.onlyAnalyse)
            this.notifier.log ("IDS_NOTIFY_DETECTING_NO_CONVERSION", detector.getName ());
        else
            this.notifier.log ("IDS_NOTIFY_DETECTING", detector.getName (), creator.getName ());
        if (this.creator != null)
            this.creator.clearCancelled ();
        this.detector.detect (detectionSettings.sourceFolder, getFilesToRead (detectionSettings, onlyContents), this::acceptMultisample, this::acceptPerformance, detectPerformances);
    }


    /**
     * Get the files which need to be read. These are the files which the user selected, if any. If
     * specific sources were selected as well, only the files which contain them are left, since all
     * other files contain nothing to convert. A contents run ignores the selected sources, since it
     * is the run which creates that selection in the first place.
     *
     * @param detectionSettings The settings of the detection process
     * @param onlyContents True if only the contents are detected
     * @return The files to read, empty to search the whole source folder
     */
    private static List<File> getFilesToRead (final DetectSettings detectionSettings, final boolean onlyContents)
    {
        if (onlyContents || detectionSettings.selectedSources.isEmpty ())
            return detectionSettings.sourceFiles;
        return new ArrayList<> (detectionSettings.selectedSources.keySet ());
    }


    /**
     * Get the sources which were found by the last contents detection run.
     *
     * @return The found sources
     */
    public List<ContentsEntry> getContentsEntries ()
    {
        return this.contentsEntries;
    }


    /**
     * Cancel the execution process.
     */
    public void cancelExecution ()
    {
        this.detector.cancel ();
        this.creator.cancel ();
    }


    /**
     * If multiple files for a library were collected, create the library.
     *
     * @param cancelled True if the process was cancelled
     */
    public void finish (final boolean cancelled)
    {
        if (!cancelled && !this.onlyAnalyse)
            try
            {
                if (!this.collectedPresetSources.isEmpty ())
                {
                    final String name = this.getPresetLibraryName (this.collectedPresetSources, this.detectionSettings.libraryName);
                    this.creator.createPresetLibrary (this.detectionSettings.outputFolder, this.collectedPresetSources, name);
                }
                else if (!this.collectedPerformanceSources.isEmpty ())
                {
                    final String name = this.getPerformanceLibraryName (this.collectedPerformanceSources, this.detectionSettings.libraryName);
                    this.creator.createPerformanceLibrary (this.detectionSettings.outputFolder, this.collectedPerformanceSources, name);
                }
            }
            catch (final IOException | RuntimeException | OutOfMemoryError ex)
            {
                this.notifier.logError (IDS_NOTIFY_SAVE_FAILED, ex);
                this.notifier.conversionFailed ();
            }

        this.notifier.log (cancelled ? "IDS_NOTIFY_CANCELLED" : "IDS_NOTIFY_FINISHED");
    }


    private void acceptMultisample (final IMultisampleSource multisampleSource)
    {
        if (this.detector.isCancelled ())
            return;

        // The index must be counted up for every detected source of a file - before anything is
        // skipped - since it identifies the source across the contents and the conversion run
        final int index = this.nextIndex (multisampleSource.getSourceFile ());

        if (this.onlyContents)
        {
            this.contentsEntries.add (new ContentsEntry (index, multisampleSource, this.detectionSettings.sourceFolder));
            this.notifier.log (IDS_NOTIFY_ANALYZE_OK, multisampleSource.getName ());
            return;
        }

        if (!this.isSelected (multisampleSource.getSourceFile (), index))
            return;

        // Log before the source is processed, so the log describes what the source contains and
        // not what the processing added (e.g. the category based default envelope)
        if (this.onlyAnalyse && this.detectionSettings.logAnalysisDetails)
            AnalysisLogger.log (this.notifier, multisampleSource);

        this.processSource (multisampleSource);

        if (this.detectionSettings.wantsMultipleFiles)
        {
            if (!this.onlyAnalyse)
                for (final IMultisampleSource source: this.splitKeySwitches (multisampleSource))
                {
                    this.ensureUniquePresetName (this.detectionSettings.outputFolder, source);
                    this.collectedPresetSources.add (source);
                }
            this.notifier.log ("IDS_NOTIFY_COLLECTING", multisampleSource.getName ());
            return;
        }

        if (this.onlyAnalyse)
        {
            this.notifier.log (IDS_NOTIFY_ANALYZE_OK, multisampleSource.getName ());
            return;
        }

        for (final IMultisampleSource source: this.splitKeySwitches (multisampleSource))
            this.createPreset (source);
    }


    /**
     * Split the given multi-sample into one multi-sample for each key-switch, if it uses
     * key-switches and the creator cannot store them. Otherwise, all articulations would play at
     * the same time.
     *
     * @param multisampleSource The multi-sample
     * @return The multi-samples to create, only the given one if it does not need to be split
     */
    private List<IMultisampleSource> splitKeySwitches (final IMultisampleSource multisampleSource)
    {
        if (this.creator.supportsKeySwitches () || !multisampleSource.hasKeySwitches ())
            return Collections.singletonList (multisampleSource);

        final List<IMultisampleSource> multisampleSources = KeySwitchSplitter.split (multisampleSource);
        this.notifier.log ("IDS_NOTIFY_KEYSWITCH_SPLIT", multisampleSource.getName (), Integer.toString (multisampleSources.size ()));
        return multisampleSources;
    }


    /**
     * Create the preset for one multi-sample.
     *
     * @param multisampleSource The multi-sample
     */
    private void createPreset (final IMultisampleSource multisampleSource)
    {
        try
        {
            // Checked before the output folder is created, so that a source which the creator
            // declines does not leave an empty folder behind
            if (!this.creator.canCreatePreset (multisampleSource))
            {
                this.notifier.conversionFailed ();
                return;
            }
            final File multisampleOutputFolder = this.calcOutputFolder (multisampleSource.getMetadata (), multisampleSource.getSubPath ());
            this.ensureUniquePresetName (multisampleOutputFolder, multisampleSource);
            this.creator.createPreset (multisampleOutputFolder, multisampleSource);
        }
        catch (final NoSuchFileException | FileNotFoundException ex)
        {
            this.notifier.logError ("IDS_NOTIFY_FILE_NOT_FOUND", ex);
            this.notifier.conversionFailed ();
        }
        catch (final IOException | RuntimeException ex)
        {
            this.notifier.logError (IDS_NOTIFY_SAVE_FAILED, ex);
            this.notifier.conversionFailed ();
        }
    }


    private void acceptPerformance (final IPerformanceSource performanceSource)
    {
        if (this.detector.isCancelled ())
            return;

        final List<IInstrumentSource> instrumentSources = performanceSource.getInstruments ();
        if (instrumentSources.isEmpty ())
            return;

        final File sourceFile = instrumentSources.get (0).getMultisampleSource ().getSourceFile ();
        final int index = this.nextIndex (sourceFile);

        if (this.onlyContents)
        {
            this.contentsEntries.add (new ContentsEntry (index, performanceSource.getName (), instrumentSources.get (0).getMultisampleSource (), this.detectionSettings.sourceFolder));
            this.notifier.log (IDS_NOTIFY_ANALYZE_OK, performanceSource.getName ());
            return;
        }

        if (!this.isSelected (sourceFile, index))
            return;

        // Log before the sources are processed, so the log describes what the source contains
        // and not what the processing added (e.g. the category based default envelope)
        if (this.onlyAnalyse && this.detectionSettings.logAnalysisDetails)
            AnalysisLogger.log (this.notifier, performanceSource);

        for (final IInstrumentSource instrumentSource: instrumentSources)
            this.processSource (instrumentSource.getMultisampleSource ());

        if (this.detectionSettings.wantsMultipleFiles)
        {
            if (!this.onlyAnalyse)
                this.collectedPerformanceSources.add (performanceSource);
            this.notifier.log ("IDS_NOTIFY_COLLECTING", performanceSource.getName ());
            return;
        }

        if (this.onlyAnalyse)
        {
            this.notifier.log ("IDS_NOTIFY_OK");
            return;
        }

        try
        {
            final File multisampleOutputFolder = this.calcOutputFolder (performanceSource.getMetadata (), instrumentSources.get (0).getMultisampleSource ().getSubPath ());
            this.creator.createPerformance (multisampleOutputFolder, performanceSource);
        }
        catch (final NoSuchFileException | FileNotFoundException ex)
        {
            this.notifier.logError ("IDS_NOTIFY_FILE_NOT_FOUND", ex);
            this.notifier.conversionFailed ();
        }
        catch (final IOException | RuntimeException ex)
        {
            this.notifier.logError (IDS_NOTIFY_SAVE_FAILED, ex);
            this.notifier.conversionFailed ();
        }
    }


    /**
     * Get the index of the next source of the given file. The sources of a file are delivered one
     * after the other, therefore the counter simply restarts whenever another file is reported.
     *
     * @param sourceFile The file which contains the source
     * @return The index of the source inside of its file
     */
    private int nextIndex (final File sourceFile)
    {
        if (this.currentSourceFile == null || !this.currentSourceFile.equals (sourceFile))
        {
            this.currentSourceFile = sourceFile;
            this.indexInFile = 0;
        }
        return this.indexInFile++;
    }


    /**
     * Check if the given source should be converted. All sources are converted if no specific ones
     * were selected.
     *
     * @param sourceFile The file which contains the source
     * @param index The index of the source inside of its file
     * @return True if it should be converted
     */
    private boolean isSelected (final File sourceFile, final int index)
    {
        if (this.detectionSettings.selectedSources.isEmpty ())
            return true;
        final Set<Integer> indices = this.detectionSettings.selectedSources.get (sourceFile);
        return indices != null && indices.contains (Integer.valueOf (index));
    }


    private void processSource (final IMultisampleSource multisampleSource)
    {
        this.limitTruncatedSamples (multisampleSource);
        ensureSafeSampleFileNames (multisampleSource);
        ensureUniqueSampleFileNames (multisampleSource);
        final int sourceMiddleRoot = getMiddleRoot (multisampleSource);
        this.processSamples (multisampleSource);
        this.applyDefaultEnvelope (multisampleSource);
        this.checkOffCenterMapping (multisampleSource, sourceMiddleRoot);
        this.checkSamplePitch (multisampleSource);
        this.checkLoopClicks (multisampleSource);
    }


    /**
     * Log a note if the samples sound away from the root keys they are mapped to, so that a preset
     * which plays one or two octaves off is found without trying it on the destination device. The
     * instrument was usually transposed when it was recorded - another footage, a frequency ratio
     * of one half or two, a transposed patch - and the source plays exactly the same way, so
     * nothing is changed. A multi-sample whose samples are not clearly pitched, or whose zones do
     * not agree with each other, is not reported at all. Since measuring the pitch takes time, the
     * check is only done if it is enabled in the settings.
     *
     * @param multisampleSource The multi-sample to check
     */
    private void checkSamplePitch (final IMultisampleSource multisampleSource)
    {
        // The transposition to the measured pitch has already reported it - but analysing does not
        // transpose
        if (!this.detectionSettings.checkSamplePitch || (!this.onlyAnalyse && this.detectionSettings.transposeToPitch && this.detectionSettings.needsProcessing ()))
            return;

        final Optional<PitchDetector.Result> result = PitchDetector.detect (multisampleSource.getGroups ());
        if (result.isEmpty ())
            return;
        final PitchDetector.Result pitch = result.get ();
        if (Math.abs (pitch.semitones ()) < MINIMUM_PITCH_OFFSET)
            return;
        this.notifier.log ("IDS_NOTIFY_SAMPLE_PITCH", multisampleSource.getName (), formatSemitones (pitch.semitones ()), Integer.toString (pitch.agreeingZones ()), Integer.toString (pitch.measuredZones ()));
    }


    /**
     * Measure how far the samples of the multi-sample sound away from their root keys and get the
     * transposition which brings them onto their keys. Only whole semitones can be moved, since the
     * transposition moves the root keys - the audio is not touched.
     *
     * @param multisampleSource The multi-sample to measure
     * @return The number of semitones to transpose, 0 if the pitch could not be measured or the
     *         samples already sound at their keys
     */
    private int measureTranspose (final IMultisampleSource multisampleSource)
    {
        final Optional<PitchDetector.Result> result = PitchDetector.detect (multisampleSource.getGroups ());
        if (result.isEmpty ())
            return 0;
        final PitchDetector.Result pitch = result.get ();
        final int transpose = (int) Math.round (-pitch.semitones ());
        if (transpose == 0)
            return 0;
        this.notifier.log ("IDS_PROCESSING_TRANSPOSE_TO_PITCH", Integer.toString (transpose), formatSemitones (pitch.semitones ()), Integer.toString (pitch.agreeingZones ()), Integer.toString (pitch.measuredZones ()));
        return transpose;
    }


    private static String formatSemitones (final double semitones)
    {
        return String.format (Locale.US, "%+.1f", Double.valueOf (semitones));
    }


    /**
     * Log a note for loops which audibly click at their wrap-around point, so the presets which
     * need the snap-to-zero-crossing or loop cross-fade processing can be found without listening
     * to every converted preset. The step is measured on the audio after the processing - before
     * any resampling of the destination format. If the loops were snapped, the note reports the
     * loops which still click and does not recommend the snapping again. If the loops which still
     * click were cross-faded, only loops which start at the beginning of their sample are left,
     * which have no audio for a cross-fade. Nothing is changed and a sample which cannot be read is
     * simply skipped. Since measuring the loops takes time, the check is only done if it is enabled
     * in the settings.
     *
     * @param multisampleSource The multi-sample to check
     */
    private void checkLoopClicks (final IMultisampleSource multisampleSource)
    {
        if (!this.detectionSettings.checkLoopClicks)
            return;

        final Optional<LoopClickDetector.Result> result = LoopClickDetector.detect (multisampleSource.getGroups ());
        if (result.isPresent ())
        {
            final LoopClickDetector.Result loopClicks = result.get ();
            final boolean processed = !this.onlyAnalyse && this.detectionSettings.needsProcessing ();
            final String messageID;
            // 0 is off and 1 is a cross-fade of 0%, which sets none
            if (processed && this.detectionSettings.crossfadeClicking && this.detectionSettings.loopCrossfades > 1)
                messageID = "IDS_NOTIFY_LOOP_CLICKS_NO_LEAD_IN";
            else if (processed && this.detectionSettings.snapLoopsToZero)
                messageID = "IDS_NOTIFY_LOOP_CLICKS_AFTER_SNAPPING";
            else
                messageID = "IDS_NOTIFY_LOOP_CLICKS";
            this.notifier.log (messageID, multisampleSource.getName (), Integer.toString (loopClicks.clickingLoops ()), Integer.toString (loopClicks.checkedLoops ()), String.format (Locale.US, "%.0f", Double.valueOf (loopClicks.worstStepPercent ())), loopClicks.worstZoneName ());
        }
    }


    /**
     * Log a note when the key in the middle of the keyboard plays the samples of the multi-sample
     * an octave or more transposed. Vintage phrase and vocal presets - one recording or its
     * velocity layers stretched across the keyboard - are often rooted far off-center, since they
     * were triggered from drum machines and sequencers rather than played on keys. The conversion
     * keeps the mapping faithfully; the note prevents mistaking it for a conversion error and names
     * the fixed transposition which plays the samples as recorded closest to the middle, in whole
     * octaves, which keep the keys in tune. A preset with more than two distinct roots is a crafted
     * multi-sample whose placement is a design decision and gets no note, nor does a mapping which
     * the processing changed - a transposition which was asked for, fixed or measured, is no
     * surprise.
     *
     * @param multisampleSource The multi-sample to check
     * @param sourceMiddleRoot The root key which the source plays at the middle of the keyboard,
     *            before the processing
     */
    private void checkOffCenterMapping (final IMultisampleSource multisampleSource, final int sourceMiddleRoot)
    {
        final int middleRoot = getMiddleRoot (multisampleSource);
        if (middleRoot < 0 || middleRoot != sourceMiddleRoot || Math.abs (middleRoot - MIDDLE_KEY) < 12)
            return;

        final Set<Integer> distinctRoots = new HashSet<> ();
        for (final IGroup group: multisampleSource.getGroups ())
            for (final ISampleZone zone: group.getSampleZones ())
            {
                final int root = zone.getKeyRoot ();
                if (root >= 0 && zone.getKeyTracking () != 0)
                    distinctRoots.add (Integer.valueOf (root));
            }
        if (distinctRoots.size () > 2)
            return;

        final int transpose = Math.clamp (Math.round ((middleRoot - MIDDLE_KEY) / 12.0) * 12, -MAXIMUM_TRANSPOSE, MAXIMUM_TRANSPOSE);
        this.notifier.log ("IDS_NOTIFY_OFF_CENTER_MAPPING", multisampleSource.getName (), formatNote (middleRoot), String.format (Locale.US, "%+d", Integer.valueOf (transpose)), formatNote (middleRoot - transpose));
    }


    /**
     * Get the root key of the zone which sounds at the middle of the keyboard - the zone whose root
     * lies closest to the middle among those covering it. Fixed-pitch zones play untransposed
     * everywhere and are ignored.
     *
     * @param multisampleSource The multi-sample
     * @return The root key or -1 if no key-tracked zone covers the middle of the keyboard
     */
    private static int getMiddleRoot (final IMultisampleSource multisampleSource)
    {
        int bestRoot = -1;
        for (final IGroup group: multisampleSource.getGroups ())
            for (final ISampleZone zone: group.getSampleZones ())
            {
                final int keyLow = Math.max (0, zone.getKeyLow ());
                final int keyHigh = zone.getKeyHigh () < 0 ? 127 : zone.getKeyHigh ();
                if (keyLow > MIDDLE_KEY || keyHigh < MIDDLE_KEY || zone.getKeyTracking () == 0)
                    continue;
                final int root = zone.getKeyRoot ();
                if (root >= 0 && root < 128 && (bestRoot < 0 || Math.abs (root - MIDDLE_KEY) < Math.abs (bestRoot - MIDDLE_KEY)))
                    bestRoot = root;
            }
        return bestRoot;
    }


    /**
     * Format a MIDI note as its note name (middle C 60 = C3) with the MIDI number.
     *
     * @param midiNote The MIDI note [0..127]
     * @return The formatted note
     */
    private static String formatNote (final int midiNote)
    {
        return NOTE_NAMES[midiNote % 12] + (midiNote / 12 - 2) + " (MIDI " + midiNote + ")";
    }


    private void processSamples (final IMultisampleSource multisampleSource)
    {
        if (this.onlyAnalyse || !this.detectionSettings.needsProcessing ())
            return;

        this.notifier.log ("IDS_PROCESSING_PROCESS");
        try
        {
            final List<IGroup> groups = multisampleSource.getNonEmptyGroups (false);

            // -----------------------------------------------------------
            // Loop cross-fade - of all loops; only of the loops which click is done below, once
            // the audio is final and the loops are snapped

            final double crossfadeFactor = Math.clamp (this.detectionSettings.loopCrossfades - 1L, 0, 100) / 100.0;
            if (this.detectionSettings.loopCrossfades > 0 && !this.detectionSettings.crossfadeClicking)
            {
                this.notifier.log ("IDS_PROCESSING_LOOP_CROSSFADE_LOG");
                for (final IGroup group: multisampleSource.getGroups ())
                    for (final ISampleZone zone: group.getSampleZones ())
                        for (final ISampleLoop loop: zone.getLoops ())
                            loop.setCrossfade (crossfadeFactor);
            }

            // -----------------------------------------------------------
            // Transpose playback by moving the sample root keys - the key ranges are not changed

            final int transpose = this.detectionSettings.transposeToPitch ? this.measureTranspose (multisampleSource) : this.detectionSettings.transposeSemitones;
            if (transpose != 0)
            {
                if (!this.detectionSettings.transposeToPitch)
                    this.notifier.log ("IDS_PROCESSING_TRANSPOSE", Integer.toString (transpose));
                for (final IGroup group: multisampleSource.getGroups ())
                    for (final ISampleZone zone: group.getSampleZones ())
                    {
                        final int keyRoot = zone.getKeyRoot ();
                        if (keyRoot >= 0)
                            zone.setKeyRoot (Math.clamp (keyRoot - (long) transpose, 0, 127));
                    }
            }

            // -----------------------------------------------------------
            // Combine split-mono samples to stereo samples if necessary for further processing

            final boolean hasMaximumNumberOfSamples = this.detectionSettings.maxNumberOfSamples > 0;
            if ((hasMaximumNumberOfSamples || this.detectionSettings.enableMakeMono) && ZoneChannels.detectChannelConfiguration (groups) == ZoneChannels.SPLIT_STEREO)
                // Hard panned zones which are not the two channels of one recording are layers
                // and must stay separate
                if (ZoneChannels.isSplitStereo (groups))
                {
                    this.notifier.log ("IDS_PROCESSING_COMBINE_TO_STEREO");
                    final Optional<List<IGroup>> stereoGroups = ZoneChannels.combineSplitStereoByKeySwitch (groups);
                    if (stereoGroups.isPresent ())
                    {
                        groups.clear ();
                        groups.addAll (stereoGroups.get ());
                    }
                    else
                        this.notifier.logError ("IDS_NOTIFY_NOT_COMBINED_TO_STEREO");
                }
                else
                    this.notifier.log ("IDS_NOTIFY_PANNED_LAYERS_NOT_COMBINED");

            // -----------------------------------------------------------
            // Reduce the number of samples if necessary

            if (hasMaximumNumberOfSamples && MultiSampleReducer.reduce (groups, this.detectionSettings.maxNumberOfSamples) > 0)
            {
                this.notifier.log ("IDS_PROCESSING_REDUCE_SAMPLES", Integer.toString (this.detectionSettings.maxNumberOfSamples));
                final List<IGroup> finalGroups = new ArrayList<> ();
                for (final IGroup group: groups)
                    if (!group.getSampleZones ().isEmpty ())
                        finalGroups.add (group);
                groups.clear ();
                groups.addAll (finalGroups);
                this.notifier.log ("IDS_NOTIFY_REDUCED_TO_NUM_SAMPLES", Integer.toString (this.detectionSettings.maxNumberOfSamples));
            }
            multisampleSource.setGroups (groups);

            // -----------------------------------------------------------
            // Audio processing

            final List<ISampleZone> sampleZones = new ArrayList<> ();
            for (final IGroup group: groups)
                sampleZones.addAll (group.getSampleZones ());

            if (this.detectionSettings.enableMakeMono)
                this.notifier.log ("IDS_PROCESSING_MAKE_MONO");
            if (this.detectionSettings.enableTrimSample)
                this.notifier.log ("IDS_PROCESSING_TRIM");
            if (this.detectionSettings.reduceBitDepth > 0)
                this.notifier.log ("IDS_PROCESSING_REDUCE_BIT_DEPTH_TO", Integer.toString (this.detectionSettings.reduceBitDepth));
            if (this.detectionSettings.reduceFrequency > 0)
                this.notifier.log ("IDS_PROCESSING_REDUCE_FREQUENCY_TO", Integer.toString (this.detectionSettings.reduceFrequency));
            if (this.detectionSettings.alwaysResample)
                this.notifier.log ("IDS_PROCESSING_ALWAYS_RESAMPLE");
            if (this.detectionSettings.enableNormalize)
                this.notifier.log ("IDS_PROCESSING_NORMALIZING");
            this.notifier.log ("IDS_NOTIFY_LINE_FEED");
            AudioSampleReducer.reduceSamples (sampleZones, this.detectionSettings.enableMakeMono, this.detectionSettings.enableTrimSample, this.detectionSettings.reduceBitDepth, this.detectionSettings.reduceFrequency, this.detectionSettings.alwaysResample, this.detectionSettings.enableNormalize, this.processedSampleData);

            // -----------------------------------------------------------
            // Snap forward loop boundaries to zero-crossings to remove loop clicks

            if (this.detectionSettings.snapLoopsToZero)
            {
                final int snapped = LoopZeroSnapper.snap (sampleZones);
                this.notifier.log ("IDS_PROCESSING_SNAP_LOOPS", Integer.toString (snapped));
            }

            // -----------------------------------------------------------
            // Cross-fade only the loops which still click

            if (this.detectionSettings.loopCrossfades > 0 && this.detectionSettings.crossfadeClicking)
            {
                final int crossfaded = crossfadeClickingLoops (groups, crossfadeFactor);
                this.notifier.log ("IDS_PROCESSING_CROSSFADE_CLICKING_LOOPS", Integer.toString (crossfaded));
            }

            // -----------------------------------------------------------
            // Convert alternating loops to forward loops - at the end, since their turning points
            // are seamless but would be detected as clicks

            if (this.detectionSettings.unrollLoops)
            {
                final LoopUnroller.Result result = LoopUnroller.unroll (sampleZones, this.processedSampleData);
                this.notifier.log ("IDS_PROCESSING_UNROLL_LOOPS", Integer.toString (result.converted ()));
                if (result.skipped () > 0)
                    this.notifier.logError ("IDS_NOTIFY_LOOPS_NOT_UNROLLED", multisampleSource.getName (), Integer.toString (result.skipped ()));
                // Zones which had the same audio but different loops need different names now
                if (result.converted () > 0)
                    ensureUniqueSampleFileNames (multisampleSource);
            }
        }
        catch (final IOException | UnsupportedAudioFileException ex)
        {
            this.notifier.logError ("IDS_NOTIFY_COULD_NOT_RESAMPLE", ex);
        }
    }


    /**
     * Set a cross-fade on the forward loops which click at their wrap-around point - measured like
     * the note about clicking loops does - and leave all other loops as they are. A cross-fade
     * blends the end of the loop with the audio in front of the loop start, so it is limited to the
     * audio which is there: a loop which starts at the beginning of its sample gets none.
     *
     * @param groups The groups whose loops to check
     * @param crossfade The cross-fade in the range of [0..1] of the loop length
     * @return The number of loops which got a cross-fade
     */
    private static int crossfadeClickingLoops (final List<IGroup> groups, final double crossfade)
    {
        int crossfaded = 0;
        if (crossfade <= 0)
            return crossfaded;
        for (final ISampleLoop loop: LoopClickDetector.findClickingLoops (groups))
        {
            final int start = loop.getStart ();
            final int length = loop.getEnd () - start + 1;
            if (start <= 0 || length <= 1)
                continue;
            loop.setCrossfade (Math.min (crossfade, (double) start / length));
            crossfaded++;
        }
        return crossfaded;
    }


    /**
     * Keep the zones whose sample file is cut off - it ends before its audio does, e.g. after an
     * interrupted copy - inside of the audio which is present. The end of that audio was already
     * faded out when the file was read, so that it does not click. The play range of a zone ends
     * with the audio, and a zone which only plays the missing part is left out. A loop which
     * reaches into the faded out or missing part is removed, since it would repeat the fade and
     * jump from silence back to the loop start, which clicks at every repeat.
     *
     * @param multisampleSource The multi-sample source
     */
    private void limitTruncatedSamples (final IMultisampleSource multisampleSource)
    {
        for (final IGroup group: multisampleSource.getGroups ())
        {
            final List<ISampleZone> zones = group.getSampleZones ();
            final List<ISampleZone> keptZones = new ArrayList<> (zones.size ());
            for (final ISampleZone zone: zones)
            {
                final Optional<WaveFile> waveFile = getTruncatedWaveFile (zone);
                if (waveFile.isEmpty () || this.limitToPresentAudio (zone, waveFile.get ()))
                    keptZones.add (zone);
                else
                    this.notifier.log ("IDS_WAV_TRUNCATED_ZONE_REMOVED", zone.getName ());
            }
            if (keptZones.size () != zones.size ())
                group.setSampleZones (keptZones);
        }
    }


    /**
     * Limit the play range and the loops of a zone to the audio which is present in its truncated
     * sample file.
     *
     * @param zone The zone
     * @param waveFile The truncated sample file of the zone
     * @return False if the zone only plays the missing part of the sample
     */
    private boolean limitToPresentAudio (final ISampleZone zone, final WaveFile waveFile)
    {
        final int presentFrames = waveFile.getFormatChunk ().calculateLength (waveFile.getDataChunk ().getData ());
        if (zone.getStart () >= presentFrames)
            return false;
        if (zone.getStop () > presentFrames)
            zone.setStop (presentFrames);

        // A loop without an end loops to the end of the sample, which is faded out now
        final int fadeOutStart = waveFile.getFadeOutStart ();
        if (zone.getLoops ().removeIf (loop -> loop.getEnd () <= 0 || loop.getEnd () >= fadeOutStart))
            this.notifier.log ("IDS_WAV_TRUNCATED_LOOP_REMOVED", zone.getName ());
        return true;
    }


    /**
     * Get the sample file of a zone if it is a WAV file which is truncated.
     *
     * @param zone The zone
     * @return The WAV file, empty if it is not truncated or the zone has no WAV file
     */
    private static Optional<WaveFile> getTruncatedWaveFile (final ISampleZone zone)
    {
        if (zone.getSampleData ().orElse (null) instanceof final WavFileSampleData wavFileSampleData)
            try
            {
                final WaveFile waveFile = wavFileSampleData.getWaveFile ();
                if (waveFile.isTruncated ())
                    return Optional.of (waveFile);
            }
            catch (final IOException _)
            {
                // A sample which cannot be read is reported by the conversion
            }
        return Optional.empty ();
    }


    /**
     * Remove critical characters from all zone names. This is the one place where the name of a
     * zone becomes a name which is safe as a file name, so the sample file which a creator writes
     * and the reference to it which it puts into the preset are derived from the same string and
     * cannot drift apart.
     *
     * @param multisampleSource The multi-sample source
     */
    private static void ensureSafeSampleFileNames (final IMultisampleSource multisampleSource)
    {
        for (final IGroup group: multisampleSource.getGroups ())
            for (final ISampleZone zone: group.getSampleZones ())
                zone.setName (SafeFileNames.create (zone.getName ()));
    }


    /**
     * Give a preset a name which no other preset of the conversion has in the same destination
     * folder. The creators name the files and folders of a preset after it - e.g. the folder of its
     * samples - so two presets of the same name (e.g. 'Dual Mode #2' in two banks of an Emax hard
     * disk image) would write their samples into one folder, where the samples of the second one
     * replace those of the first one. The second one gets the suffix ' (2)', like a file which
     * createUniqueFilename names.
     *
     * @param folder The destination folder of the preset
     * @param multisampleSource The preset
     */
    private void ensureUniquePresetName (final File folder, final IMultisampleSource multisampleSource)
    {
        final Set<String> names = this.createdPresetNames.computeIfAbsent (folder, _ -> new HashSet<> ());
        final String name = multisampleSource.getName ();
        String uniqueName = name;
        int counter = 1;
        while (!names.add (SafeFileNames.create (uniqueName).toLowerCase (Locale.US)))
        {
            counter++;
            uniqueName = name + " (" + counter + ")";
        }
        if (counter == 1)
            return;
        this.notifier.log ("IDS_NOTIFY_PRESET_RENAMED", name, uniqueName);
        multisampleSource.setName (uniqueName);
    }


    /**
     * Give zones which have the same name but play different audio different names. The name of a
     * zone becomes the name of its sample file, so such zones would end up in one file and all but
     * one of them would play the wrong audio, e.g. the two different voices 'Vox 1 C3' of the
     * Emulator II disk '60's Organ'. Names which differ only in case address the same file on
     * Windows and macOS. Zones which play the same audio keep their common name: the same sample
     * data, or sample data of the same format and content, e.g. a SoundFont sample which several
     * zones play. The content is only compared for zones whose names clash.
     *
     * @param multisampleSource The multi-sample source
     */
    private static void ensureUniqueSampleFileNames (final IMultisampleSource multisampleSource)
    {
        final Set<String> usedNames = new HashSet<> ();
        for (final IGroup group: multisampleSource.getGroups ())
            for (final ISampleZone zone: group.getSampleZones ())
                usedNames.add (zone.getName ().toLowerCase (Locale.US));

        final Map<String, List<NamedAudio>> audiosByName = new HashMap<> ();
        final Map<ISampleData, byte []> fingerprints = new IdentityHashMap<> ();
        for (final IGroup group: multisampleSource.getGroups ())
            for (final ISampleZone zone: group.getSampleZones ())
            {
                final Optional<ISampleData> sampleData = zone.getSampleData ();
                if (sampleData.isEmpty ())
                    continue;
                final List<NamedAudio> audios = audiosByName.computeIfAbsent (zone.getName ().toLowerCase (Locale.US), _ -> new ArrayList<> ());
                final Optional<NamedAudio> sameAudio = audios.stream ().filter (audio -> isSameAudio (audio.sampleData (), sampleData.get (), fingerprints)).findFirst ();
                if (sameAudio.isPresent ())
                {
                    zone.setName (sameAudio.get ().name ());
                    continue;
                }
                if (!audios.isEmpty ())
                {
                    int number = audios.size () + 1;
                    while (usedNames.contains ((zone.getName () + " " + number).toLowerCase (Locale.US)))
                        number++;
                    zone.setName (zone.getName () + " " + number);
                    usedNames.add (zone.getName ().toLowerCase (Locale.US));
                }
                audios.add (new NamedAudio (sampleData.get (), zone.getName ()));
            }
    }


    /**
     * Check if two sample data play the same audio: they are the same object or have the same
     * format and content.
     *
     * @param first The first sample data
     * @param second The second sample data
     * @param fingerprints The fingerprints of the content which were already calculated
     * @return True if the audio is the same; also if it cannot be read, since then nothing can be
     *         written anyway
     */
    private static boolean isSameAudio (final ISampleData first, final ISampleData second, final Map<ISampleData, byte []> fingerprints)
    {
        if (first == second)
            return true;
        try
        {
            final IAudioMetadata firstMetadata = first.getAudioMetadata ();
            final IAudioMetadata secondMetadata = second.getAudioMetadata ();
            if (firstMetadata.getChannels () != secondMetadata.getChannels () || firstMetadata.getSampleRate () != secondMetadata.getSampleRate () || firstMetadata.getBitResolution () != secondMetadata.getBitResolution () || firstMetadata.getNumberOfSamples () != secondMetadata.getNumberOfSamples ())
                return false;
            return Arrays.equals (getFingerprint (first, fingerprints), getFingerprint (second, fingerprints));
        }
        catch (final IOException _)
        {
            return true;
        }
    }


    /**
     * Get the fingerprint of the content of a sample data, calculated once.
     *
     * @param sampleData The sample data
     * @param fingerprints The fingerprints which were already calculated
     * @return The fingerprint
     * @throws IOException Could not read the sample data
     */
    private static byte [] getFingerprint (final ISampleData sampleData, final Map<ISampleData, byte []> fingerprints) throws IOException
    {
        final byte [] existing = fingerprints.get (sampleData);
        if (existing != null)
            return existing;
        try (final DigestOutputStream output = new DigestOutputStream (OutputStream.nullOutputStream (), MessageDigest.getInstance ("SHA-256")))
        {
            sampleData.writeSample (output);
            final byte [] fingerprint = output.getMessageDigest ().digest ();
            fingerprints.put (sampleData, fingerprint);
            return fingerprint;
        }
        catch (final NoSuchAlgorithmException ex)
        {
            throw new IOException (ex);
        }
    }


    /**
     * Apply a volume envelopes if none are set based on the category of the multi-sample source.
     *
     * @param multisampleSource The multi-sample source
     */
    private void applyDefaultEnvelope (final IMultisampleSource multisampleSource)
    {
        final String category = multisampleSource.getMetadata ().getCategory ();
        boolean wasSet = false;
        final IEnvelope defaultEnvelope = DefaultEnvelope.getDefaultEnvelope (category);
        for (final IGroup group: multisampleSource.getGroups ())
            for (final ISampleZone zone: group.getSampleZones ())
            {
                final IEnvelope volumeEnvelope = zone.getAmplitudeEnvelopeModulator ().getSource ();
                if (!volumeEnvelope.isSet ())
                {
                    volumeEnvelope.set (defaultEnvelope);
                    wasSet = true;
                }
            }
        if (wasSet)
            this.notifier.log ("IDS_NOTIFY_APPLY_DEFAULT_ENVELOPE", category.isBlank () ? "Unknown" : category);
    }


    /**
     * Get the folder in which to store a preset or performance and create it if necessary. If
     * enabled, there is one folder for each category which contains the folder structure of the
     * source.
     *
     * @param metadata The metadata of the preset or performance
     * @param parts The name of the multi-sample followed by the names of its folders
     * @return The folder
     * @throws IOException Could not create the folder
     */
    private File calcOutputFolder (final IMetadata metadata, final String [] parts) throws IOException
    {
        File result = this.detectionSettings.outputFolder;

        if (this.detectionSettings.createCategoryFolders)
        {
            final String category = metadata.getCategory ();
            result = createFolder (result, category == null || category.isBlank () ? TagDetector.CATEGORY_UNKNOWN : SafeFileNames.create (category.trim ()));
        }

        if (this.detectionSettings.createFolderStructure)
            for (int i = parts.length - 2; i >= 1; i--)
                result = createFolder (result, parts[i]);

        return result;
    }


    /**
     * Create a sub-folder if it does not already exist.
     *
     * @param parentFolder The folder in which to create the folder
     * @param name The name of the folder
     * @return The folder
     * @throws IOException Could not create the folder
     */
    private static File createFolder (final File parentFolder, final String name) throws IOException
    {
        final File folder = new File (parentFolder, name);
        if (!folder.exists () && !folder.mkdirs ())
            throw new IOException (Functions.getMessage ("IDS_NOTIFY_FOLDER_COULD_NOT_BE_CREATED", folder.getAbsolutePath ()));
        return folder;
    }


    private String getPresetLibraryName (final List<IMultisampleSource> multisampleSources, final String libraryName)
    {
        final String name = this.detectionSettings.wantsMultipleFiles && !libraryName.isEmpty () ? libraryName : multisampleSources.get (0).getName ();
        return SafeFileNames.create (name);
    }


    private String getPerformanceLibraryName (final List<IPerformanceSource> performanceSources, final String libraryName)
    {
        final String name = this.detectionSettings.wantsMultipleFiles && !libraryName.isEmpty () ? libraryName : performanceSources.get (0).getName ();
        return SafeFileNames.create (name);
    }


    /**
     * The audio of a zone and the name which its sample file gets.
     *
     * @param sampleData The audio
     * @param name The name
     */
    private record NamedAudio (ISampleData sampleData, String name)
    {
        // Intentionally empty
    }
}
