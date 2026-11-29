package com.example.pdf

import com.example.domain.model.NotebookTemplate
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets

/**
 * Generates clean, valid PDF 1.4 documents with real searchable text streams
 * for bundled medical study guides and custom clinical notebooks.
 */
object MedicalPdfSeeder {

    data class SeedDocumentSpec(
        val id: String,
        val fileName: String,
        val title: String,
        val folderId: String,
        val pages: List<List<PdfLine>>
    )

    data class PdfLine(
        val text: String,
        val fontSize: Int = 11,
        val bold: Boolean = false,
        val colorRgb: Triple<Float, Float, Float> = Triple(0.08f, 0.12f, 0.18f),
        val spaceBefore: Int = 6
    )

    fun starterSpecs(): List<SeedDocumentSpec> = listOf(
        SeedDocumentSpec(
            id = "seed_cardio_ecg",
            fileName = "cardiovascular_ecg_atlas.pdf",
            title = "Cardiovascular Physiology & ECG Atlas",
            folderId = "folder_cardiology",
            pages = listOf(
                listOf(
                    PdfLine("CLINNOTE MEDICAL STUDY SERIES", 9, true, Triple(0.05f, 0.43f, 0.54f), 0),
                    PdfLine("Cardiovascular Physiology & 12-Lead ECG Interpretation", 18, true, Triple(0.06f, 0.09f, 0.16f), 10),
                    PdfLine("1. Cardiac Conduction System & Action Potential", 13, true, Triple(0.05f, 0.43f, 0.54f), 16),
                    PdfLine("SA Node (60-100 bpm) -> Internodal Tracts -> AV Node (40-60 bpm, 0.1s delay)", 11, false, spaceBefore = 8),
                    PdfLine("-> Bundle of His -> Left & Right Bundle Branches -> Purkinje Fibers (20-40 bpm).", 11, false, spaceBefore = 4),
                    PdfLine("Phase 0 (Rapid Depolarization): Fast voltage-gated Na+ influx (INa).", 11, false, spaceBefore = 8),
                    PdfLine("Phase 1 (Initial Repolarization): Transient outward K+ efflux (Ito).", 11, false, spaceBefore = 4),
                    PdfLine("Phase 2 (Plateau): Balance of inward L-type Ca2+ current and outward K+ delayed rectifier.", 11, false, spaceBefore = 4),
                    PdfLine("Phase 3 (Repolarization): Rapid K+ efflux; L-type Ca2+ channels close.", 11, false, spaceBefore = 4),
                    PdfLine("Phase 4 (Resting Membrane Potential): ~ -90 mV maintained by Na+/K+ ATPase.", 11, false, spaceBefore = 4),
                    PdfLine("2. Normal Intervals & Clinical Thresholds", 13, true, Triple(0.05f, 0.43f, 0.54f), 16),
                    PdfLine("- PR Interval: 120 - 200 ms (3 to 5 small boxes). Prolonged >200 ms indicates AV block.", 11, false, spaceBefore = 8),
                    PdfLine("- QRS Duration: < 120 ms (< 3 small boxes). Wide QRS suggests BBB or ventricular origin.", 11, false, spaceBefore = 5),
                    PdfLine("- QTc Interval (Bazett): < 450 ms men, < 460 ms women. Risk of Torsades de Pointes >500 ms.", 11, false, spaceBefore = 5),
                    PdfLine("- ST Segment: Isoelectric. Elevation >= 1 mm in 2 contiguous leads suggests STEMI.", 11, false, spaceBefore = 5)
                ),
                listOf(
                    PdfLine("Page 2 - Coronary Territories & STEMI Localization", 15, true, Triple(0.05f, 0.43f, 0.54f), 0),
                    PdfLine("Anterior / Septal Territory (LAD): Leads V1, V2, V3, V4", 12, true, spaceBefore = 12),
                    PdfLine("Watch for reciprocal ST depression in inferior leads (II, III, aVF). High risk of cardiogenic shock.", 11, false, spaceBefore = 5),
                    PdfLine("Inferior Territory (RCA ~85%, LCx ~15%): Leads II, III, aVF", 12, true, spaceBefore = 12),
                    PdfLine("Obtain right-sided lead V4R to exclude Right Ventricular infarction before administering nitrates.", 11, false, spaceBefore = 5),
                    PdfLine("Lateral Territory (LCx / Diagonal LAD): Leads I, aVL, V5, V6", 12, true, spaceBefore = 12),
                    PdfLine("Posterior STEMI: Tall R waves and ST depression in V1-V3; confirm with V7-V9.", 11, false, spaceBefore = 6),
                    PdfLine("Clinical Pearl - Sgarbossa Criteria in LBBB:", 12, true, Triple(0.75f, 0.15f, 0.15f), 14),
                    PdfLine("1) Concordant ST elevation >= 1 mm (5 pts); 2) Concordant ST depression >= 1 mm in V1-V3 (3 pts);", 11, false, spaceBefore = 5),
                    PdfLine("3) Discordant ST elevation >= 5 mm (or modified ratio >= 0.25 of S wave).", 11, false, spaceBefore = 4)
                ),
                listOf(
                    PdfLine("Page 3 - Tachyarrhythmias & Acute Management", 15, true, Triple(0.05f, 0.43f, 0.54f), 0),
                    PdfLine("Narrow Complex Regular Tachycardia (AVNRT / AVRT):", 12, true, spaceBefore = 12),
                    PdfLine("- Unstable (hypotension, altered mental status, chest pain): Synchronized DC cardioversion.", 11, false, spaceBefore = 6),
                    PdfLine("- Stable: Vagal maneuvers -> Adenosine 6 mg rapid IV push, then 12 mg if persistent.", 11, false, spaceBefore = 5),
                    PdfLine("Atrial Fibrillation (Irregularly Irregular, No Discrete P Waves):", 12, true, spaceBefore = 12),
                    PdfLine("- Rate control: Beta-blockers (Metoprolol) or non-DHP CCBs (Diltiazem) if EF preserved.", 11, false, spaceBefore = 5),
                    PdfLine("- Anticoagulation: Calculate CHA2DS2-VASc score; DOAC preferred over warfarin unless mechanical valve.", 11, false, spaceBefore = 5),
                    PdfLine("Monomorphic Ventricular Tachycardia:", 12, true, spaceBefore = 12),
                    PdfLine("- Pulseless: Immediate unsynchronized defibrillation + high-quality CPR + Epinephrine.", 11, false, spaceBefore = 5),
                    PdfLine("- Stable with pulse: Amiodarone 150 mg IV over 10 min or Procainamide.", 11, false, spaceBefore = 5)
                ),
                listOf(
                    PdfLine("Page 4 - Heart Sounds & Valvular Murmurs Summary", 15, true, Triple(0.05f, 0.43f, 0.54f), 0),
                    PdfLine("Aortic Stenosis: Harsh crescendo-decrescendo systolic murmur at right 2nd ICS, radiates to carotids.", 11, false, spaceBefore = 10),
                    PdfLine("Triad of symptoms: Angina, Syncope, Dyspnea (heart failure). Pulsus parvus et tardus.", 11, false, spaceBefore = 5),
                    PdfLine("Mitral Regurgitation: Holosystolic blowing murmur at apex, radiates to left axilla.", 11, false, spaceBefore = 10),
                    PdfLine("Aortic Regurgitation: Early diastolic decrescendo murmur along left sternal border; wide pulse pressure.", 11, false, spaceBefore = 10),
                    PdfLine("Mitral Stenosis: Opening snap followed by mid-diastolic rumble at apex; associated with atrial fibrillation.", 11, false, spaceBefore = 10),
                    PdfLine("Study Worksheet Area (Use Pen / Highlighter to sketch Wiggers Diagram below):", 11, true, Triple(0.05f, 0.43f, 0.54f), 18)
                )
            )
        ),
        SeedDocumentSpec(
            id = "seed_renal_pharm",
            fileName = "renal_electrolyte_pharmacology.pdf",
            title = "Renal & Electrolyte Pharmacology",
            folderId = "folder_pharmacology",
            pages = listOf(
                listOf(
                    PdfLine("CLINNOTE PHARMACOLOGY COMPENDIUM", 9, true, Triple(0.06f, 0.46f, 0.43f), 0),
                    PdfLine("Diuretics, RAAS Inhibitors & Electrolyte Homeostasis", 18, true, Triple(0.06f, 0.09f, 0.16f), 10),
                    PdfLine("1. Nephron Segmental Pharmacology", 13, true, Triple(0.06f, 0.46f, 0.43f), 14),
                    PdfLine("Proximal Convoluted Tubule (Acetazolamide): Carbonic anhydrase inhibitor.", 11, true, spaceBefore = 8),
                    PdfLine("Decreases HCO3- reabsorption -> metabolic acidosis; used for glaucoma, altitude sickness, IIH.", 11, false, spaceBefore = 4),
                    PdfLine("Thick Ascending Limb (Furosemide, Bumetanide, Torsemide): Inhibits NKCC2 cotransporter.", 11, true, spaceBefore = 10),
                    PdfLine("Abolishes lumen-positive potential -> increases Ca2+ and Mg2+ excretion ('Loops Lose Calcium').", 11, false, spaceBefore = 4),
                    PdfLine("Adverse effects: Ototoxicity, hypokalemia, metabolic alkalosis, hyperuricemia, sulfa allergy.", 11, false, spaceBefore = 4),
                    PdfLine("Distal Convoluted Tubule (Hydrochlorothiazide, Chlorthalidone): Inhibits NCC cotransporter.", 11, true, spaceBefore = 10),
                    PdfLine("Increases Ca2+ reabsorption (protective against calcium oxalate nephrolithiasis).", 11, false, spaceBefore = 4)
                ),
                listOf(
                    PdfLine("Page 2 - Potassium-Sparing Agents & Hyperkalemia Protocol", 15, true, Triple(0.06f, 0.46f, 0.43f), 0),
                    PdfLine("Collecting Duct Agents:", 12, true, spaceBefore = 10),
                    PdfLine("- Spironolactone / Eplerenone: Aldosterone receptor antagonists. Proven mortality benefit in HFrEF.", 11, false, spaceBefore = 6),
                    PdfLine("- Amiloride / Triamterene: Direct ENaC channel blockers; useful in lithium-induced nephrogenic DI.", 11, false, spaceBefore = 5),
                    PdfLine("Acute Hyperkalemia Management (K+ > 6.5 mEq/L or ECG Changes):", 12, true, Triple(0.75f, 0.15f, 0.15f), 14),
                    PdfLine("1. Stabilize myocardium: Calcium gluconate 10% (1-2 g IV over 2-5 min). Does NOT lower serum K+.", 11, false, spaceBefore = 6),
                    PdfLine("2. Shift K+ intracellularly: Regular Insulin 10 U IV + D50W, plus nebulized Albuterol.", 11, false, spaceBefore = 5),
                    PdfLine("3. Eliminate total body K+: Loop diuretic (if euvolemic/making urine), patiromer/SZC, or hemodialysis.", 11, false, spaceBefore = 5)
                ),
                listOf(
                    PdfLine("Page 3 - RAAS Blockade & Acid-Base Calculations", 15, true, Triple(0.06f, 0.46f, 0.43f), 0),
                    PdfLine("ACE Inhibitors (-pril) vs ARBs (-sartan):", 12, true, spaceBefore = 10),
                    PdfLine("Dilate efferent arteriole -> decrease intraglomerular pressure -> slow diabetic nephropathy.", 11, false, spaceBefore = 5),
                    PdfLine("Contraindications: Pregnancy (teratogenic), bilateral renal artery stenosis, history of angioedema.", 11, false, spaceBefore = 5),
                    PdfLine("Anion Gap = Na+ - (Cl- + HCO3-) [Normal: 8 - 12 mEq/L]", 12, true, Triple(0.05f, 0.43f, 0.54f), 14),
                    PdfLine("Winter's Formula (Expected PaCO2 in Metabolic Acidosis): 1.5 x [HCO3-] + 8 +/- 2", 11, false, spaceBefore = 6)
                )
            )
        ),
        SeedDocumentSpec(
            id = "seed_neuro_cranial",
            fileName = "cranial_nerves_neuroanatomy.pdf",
            title = "Cranial Nerves & Brainstem Atlas",
            folderId = "folder_neuro",
            pages = listOf(
                listOf(
                    PdfLine("CLINNOTE NEUROANATOMY REFERENCE", 9, true, Triple(0.42f, 0.18f, 0.72f), 0),
                    PdfLine("Cranial Nerves I - XII & Brainstem Vascular Syndromes", 18, true, Triple(0.06f, 0.09f, 0.16f), 10),
                    PdfLine("Cribriform Plate: CN I (Olfactory) - Anosmia after anterior skull base fracture.", 11, false, spaceBefore = 10),
                    PdfLine("Optic Canal: CN II (Optic) - Afferent limb of pupillary light reflex.", 11, false, spaceBefore = 6),
                    PdfLine("Superior Orbital Fissure: CN III, IV, V1, VI - Cavernous sinus thrombosis affects all + V2.", 11, false, spaceBefore = 6),
                    PdfLine("CN III Palsy: 'Down and out' eye, ptosis, dilated pupil if compressive (PCom aneurysm).", 11, false, spaceBefore = 6),
                    PdfLine("Internal Acoustic Meatus: CN VII (Facial) & CN VIII (Vestibulocochlear).", 11, false, spaceBefore = 6),
                    PdfLine("Jugular Foramen: CN IX, X, XI - Hoarseness, dysphagia, uvula deviates away from lesion.", 11, false, spaceBefore = 6),
                    PdfLine("Hypoglossal Canal: CN XII - Tongue deviates TOWARD the side of the lower motor neuron lesion.", 11, false, spaceBefore = 6)
                ),
                listOf(
                    PdfLine("Page 2 - Rule of 4s: Brainstem Localization", 15, true, Triple(0.42f, 0.18f, 0.72f), 0),
                    PdfLine("4 Midline Structures ('M's): Motor pathway (Corticospinal), Medial lemniscus, MLF, Motor nuclei (III, IV, VI, XII).", 11, false, spaceBefore = 10),
                    PdfLine("4 Lateral Structures ('S's): Spinocerebellar, Spinothalamic, Sensory nucleus of V, Sympathetic pathway.", 11, false, spaceBefore = 8),
                    PdfLine("Lateral Medullary (Wallenberg) Syndrome - PICA Occlusion:", 12, true, spaceBefore = 12),
                    PdfLine("Ipsilateral Horner syndrome, facial pain/temp loss, ataxia, dysphagia/hoarseness (Nucleus ambiguus).", 11, false, spaceBefore = 5),
                    PdfLine("Contralateral loss of body pain and temperature sensation (Spinothalamic tract).", 11, false, spaceBefore = 4)
                ),
                listOf(
                    PdfLine("Page 3 - Clinical Stroke Scales & NIHSS Checklist", 15, true, Triple(0.42f, 0.18f, 0.72f), 0),
                    PdfLine("Rapid bedside checklist for acute ischemic stroke evaluation (< 4.5h thrombolysis window):", 11, false, spaceBefore = 10),
                    PdfLine("1. Confirm Last Known Well (LKW) time and obtain stat non-contrast head CT to rule out hemorrhage.", 11, false, spaceBefore = 6),
                    PdfLine("2. Blood glucose check (exclude hypoglycemia mimic); BP target < 185/110 mmHg before Alteplase/Tenecteplase.", 11, false, spaceBefore = 6),
                    PdfLine("3. CTA head/neck for large vessel occlusion (ICA, M1 MCA, Basilar) -> mechanical thrombectomy up to 24h.", 11, false, spaceBefore = 6)
                )
            )
        )
    )

    fun writeSpecPdf(spec: SeedDocumentSpec, outFile: File) {
        val pageStreamBodies = spec.pages.map { lines -> buildTextPageStream(lines) }
        writePdfDocument(pageStreamBodies, outFile)
    }

    fun writeNotebookPdf(title: String, template: NotebookTemplate, pageCount: Int, outFile: File) {
        val streams = (0 until pageCount).map { pageIdx ->
            buildNotebookPageStream(title, template, pageIdx + 1)
        }
        writePdfDocument(streams, outFile)
    }

    private fun buildTextPageStream(lines: List<PdfLine>): String {
        val sb = StringBuilder()
        // Subtle top header rule
        sb.append("0.88 0.91 0.94 RG 0.8 w 48 795 m 547 795 l S\n")
        var y = 768
        lines.forEach { line ->
            y -= line.spaceBefore
            if (y < 60) return@forEach
            val fontRef = if (line.bold) "/F2" else "/F1"
            val r = line.colorRgb.first
            val g = line.colorRgb.second
            val b = line.colorRgb.third
            val wrapped = wrapText(line.text, if (line.fontSize >= 15) 54 else 82)
            wrapped.forEach { segment ->
                if (y < 60) return@forEach
                sb.append("BT\n")
                sb.append("$fontRef ${line.fontSize} Tf\n")
                sb.append("$r $g $b rg\n")
                sb.append("1 0 0 1 52 $y Tm\n")
                sb.append("(${escapePdfString(segment)}) Tj\n")
                sb.append("ET\n")
                y -= (line.fontSize + 5)
            }
        }
        // Subtle footer
        sb.append("BT /F1 8 Tf 0.45 0.50 0.58 rg 1 0 0 1 52 34 Tm (Smart PDF Study Document) Tj ET\n")
        return sb.toString()
    }

    private fun buildNotebookPageStream(title: String, template: NotebookTemplate, pageNumber: Int): String {
        val sb = StringBuilder()
        // Header text
        sb.append("BT /F2 12 Tf 0.08 0.12 0.18 rg 1 0 0 1 48 798 Tm (${escapePdfString(title)}) Tj ET\n")
        sb.append("BT /F1 9 Tf 0.42 0.48 0.55 rg 1 0 0 1 495 798 Tm (Page $pageNumber) Tj ET\n")
        sb.append("0.78 0.83 0.88 RG 1.0 w 48 784 m 547 784 l S\n")

        when (template) {
            NotebookTemplate.BLANK -> Unit
            NotebookTemplate.RULED -> {
                sb.append("0.88 0.91 0.95 RG 0.6 w\n")
                var y = 754
                while (y >= 56) {
                    sb.append("48 $y m 547 $y l S\n")
                    y -= 24
                }
            }
            NotebookTemplate.GRID -> {
                sb.append("0.90 0.93 0.96 RG 0.45 w\n")
                var x = 48
                while (x <= 548) {
                    sb.append("$x 54 m $x 774 l S\n")
                    x += 20
                }
                var y = 54
                while (y <= 774) {
                    sb.append("48 $y m 548 $y l S\n")
                    y += 20
                }
            }
            NotebookTemplate.CORNELL -> {
                // Cue column vertical divider + summary horizontal divider
                sb.append("0.82 0.35 0.35 RG 0.9 w 185 160 m 185 784 l S\n")
                sb.append("0.08 0.45 0.58 RG 0.9 w 48 160 m 547 160 l S\n")
                sb.append("BT /F2 9 Tf 0.45 0.50 0.58 rg 1 0 0 1 52 768 Tm (CUES / KEYWORDS) Tj ET\n")
                sb.append("BT /F2 9 Tf 0.45 0.50 0.58 rg 1 0 0 1 196 768 Tm (CLINICAL NOTES) Tj ET\n")
                sb.append("BT /F2 9 Tf 0.45 0.50 0.58 rg 1 0 0 1 52 144 Tm (SUMMARY) Tj ET\n")
                sb.append("0.89 0.92 0.96 RG 0.55 w\n")
                var y = 744
                while (y >= 180) {
                    sb.append("48 $y m 547 $y l S\n")
                    y -= 24
                }
            }
        }
        return sb.toString()
    }

    private fun writePdfDocument(pageStreams: List<String>, outFile: File) {
        outFile.parentFile?.mkdirs()
        // Object layout:
        // 1: Catalog, 2: Pages, 3: Font F1 (Helvetica), 4: Font F2 (Helvetica-Bold)
        // For each page i: PageObj = 5 + i*2, ContentObj = 6 + i*2
        val objects = mutableListOf<String>()
        val pageIds = pageStreams.indices.map { 5 + it * 2 }
        objects.add("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")
        objects.add("2 0 obj\n<< /Type /Pages /Kids [${pageIds.joinToString(" ") { "$it 0 R" }}] /Count ${pageIds.size} >>\nendobj\n")
        objects.add("3 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>\nendobj\n")
        objects.add("4 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold /Encoding /WinAnsiEncoding >>\nendobj\n")

        pageStreams.forEachIndexed { idx, stream ->
            val pageObjId = 5 + idx * 2
            val contentObjId = 6 + idx * 2
            val streamBytes = stream.toByteArray(StandardCharsets.ISO_8859_1)
            objects.add(
                "$pageObjId 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] " +
                    "/Resources << /Font << /F1 3 0 R /F2 4 0 R >> >> /Contents $contentObjId 0 R >>\nendobj\n"
            )
            objects.add(
                "$contentObjId 0 obj\n<< /Length ${streamBytes.size} >>\nstream\n$stream\nendstream\nendobj\n"
            )
        }

        val out = ByteArrayOutputStream()
        val header = "%PDF-1.4\n".toByteArray(StandardCharsets.ISO_8859_1)
        out.write(header)

        val offsets = mutableListOf<Int>()
        objects.forEach { objStr ->
            offsets.add(out.size())
            out.write(objStr.toByteArray(StandardCharsets.ISO_8859_1))
        }

        val xrefOffset = out.size()
        val xref = StringBuilder()
        xref.append("xref\n0 ${objects.size + 1}\n")
        xref.append("0000000000 65535 f \n")
        offsets.forEach { off ->
            xref.append(String.format("%010d 00000 n \n", off))
        }
        xref.append("trailer\n<< /Size ${objects.size + 1} /Root 1 0 R >>\nstartxref\n$xrefOffset\n%%EOF\n")
        out.write(xref.toString().toByteArray(StandardCharsets.ISO_8859_1))

        outFile.writeBytes(out.toByteArray())
    }

    private fun wrapText(text: String, maxChars: Int): List<String> {
        if (text.length <= maxChars) return listOf(text)
        val result = mutableListOf<String>()
        var remaining = text
        while (remaining.length > maxChars) {
            val cut = remaining.lastIndexOf(' ', maxChars).let { if (it <= 0) maxChars else it }
            result.add(remaining.substring(0, cut).trimEnd())
            remaining = remaining.substring(cut).trimStart()
        }
        if (remaining.isNotEmpty()) result.add(remaining)
        return result
    }

    private fun escapePdfString(input: String): String =
        input.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")
}
