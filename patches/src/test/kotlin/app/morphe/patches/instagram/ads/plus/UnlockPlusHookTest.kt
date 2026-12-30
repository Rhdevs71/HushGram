/*
 * Copyright 2026 HushGram contributors
 * https://github.com/SysAdminDoc/HushGram
 */
package app.morphe.patches.instagram.ads.plus

import app.morphe.ExtensionDex
import app.morphe.PatchContexts
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OffsetInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class UnlockPlusHookTest {
    private val checker = "Lfixture/Benefits;"
    private val entry = "Lfixture/Entry;"

    /** The hooks the patch writes are in the UnlockPlus the bundle ships, public and static. */
    @Test
    fun theHooksAreInTheExtension() {
        val declared = ExtensionDex.classDef(PLUS_BENEFIT.substringBefore("->")).methods
            .filter { AccessFlags.PUBLIC.isSet(it.accessFlags) && AccessFlags.STATIC.isSet(it.accessFlags) }
            .map { "${it.name}(${it.parameterTypes.joinToString("")})${it.returnType}" }
        assertTrue("$PLUS_BENEFIT is not in the extension: $declared", PLUS_BENEFIT.substringAfter("->") in declared)
        assertTrue("$PLUS_UPSELL_HIDE is not in the extension: $declared", PLUS_UPSELL_HIDE.substringAfter("->") in declared)
    }

    /**
     * The benefit check asks the hook first, with the benefit's name: a yes returns at once, a no
     * lands on the first stock instruction, and every stock instruction stays in order. The
     * private namesake beside it is left alone.
     */
    @Test
    fun theCheckerAsksTheHookFirst() {
        val context = PatchContexts.of(classes())
        val stock = context.checker().code()

        val found = findPlusBenefitChecker()
        assertEquals("the checker's class", checker, found.definingClass)
        assertEquals("the checker", "has", found.name)
        unlockPlusBenefits(found)

        val patched = context.checker().code()
        assertEquals("the first call", PLUS_BENEFIT, patched[0].referenceText())
        assertEquals("the call", Opcode.INVOKE_STATIC, patched[0].opcode)
        assertEquals("the answer", Opcode.MOVE_RESULT, patched[1].opcode)
        assertEquals("the answer's register", 0, (patched[1] as OneRegisterInstruction).registerA)
        assertEquals("the branch", Opcode.IF_EQZ, patched[2].opcode)
        assertEquals("the early return", Opcode.RETURN, patched[3].opcode)
        val units = patched.runningFold(0) { sum, instruction -> sum + instruction.codeUnits }
        assertEquals("a no lands on the first stock instruction", units[4],
            units[2] + (patched[2] as OffsetInstruction).codeOffset)
        assertTrue("stock instructions kept in order", isKept(stock, patched))
        assertEquals("the namesake is untouched", 0,
            context.mutableClassDefBy(checker).methods.single { it.name == "hasQuietly" }
                .code().count { it.referenceText() == PLUS_BENEFIT })
    }

    /** A build the patch can't read fails at patch time, saying what it found, before anything is written. */
    @Test
    fun aBuildThePatchCantReadFailsBeforeAnythingChanges() {
        val cases = listOf(
            classes(checkerPublic = false) to "expected one Plus benefit checker beside \"$PLUS_BENEFIT_ACTIVE\", found 0",
            classes(twoCheckers = true) to "expected one Plus benefit checker beside \"$PLUS_BENEFIT_ACTIVE\", found 2",
            classes(entryLoads = false) to "expected one subscription entry point loading \"$PLUS_UPSELL_ENTRY\", found 0",
            classes(twoEntries = true) to "expected one subscription entry point loading \"$PLUS_UPSELL_ENTRY\", found 2",
        )
        for ((classes, message) in cases) {
            val context = PatchContexts.of(classes)
            val failure = assertThrows(message, PatchException::class.java) {
                val foundChecker = findPlusBenefitChecker()
                val foundEntry = findSubscriptionUpsell()
                unlockPlusBenefits(foundChecker)
                holdSubscriptionUpsell(foundEntry)
            }
            assertTrue("$message: ${failure.message}", failure.message!!.contains(message))
            val written = classes.map { it.type }.flatMap { type -> context.mutableClassDefBy(type).methods }
                .filter { method -> method.code().any {
                    it.referenceText() == PLUS_BENEFIT || it.referenceText() == PLUS_UPSELL_HIDE
                } }
            assertTrue("$message: something was written to $written", written.isEmpty())
        }
    }

    /** The subscription entry point asks the hook first and hands back on a yes, stock kept in order. */
    @Test
    fun theEntryPointAsksTheHookFirst() {
        val context = PatchContexts.of(classes())
        val stock = context.entry().code()

        val found = findSubscriptionUpsell()
        assertEquals("the entry point's class", entry, found.definingClass)
        holdSubscriptionUpsell(found)

        val patched = context.entry().code()
        assertEquals("the first call", PLUS_UPSELL_HIDE, patched[0].referenceText())
        assertEquals("the answer", Opcode.MOVE_RESULT, patched[1].opcode)
        assertEquals("the branch", Opcode.IF_EQZ, patched[2].opcode)
        assertEquals("the early return", Opcode.RETURN_VOID, patched[3].opcode)
        val units = patched.runningFold(0) { sum, instruction -> sum + instruction.codeUnits }
        assertEquals("a no lands on the first stock instruction", units[4],
            units[2] + (patched[2] as OffsetInstruction).codeOffset)
        assertTrue("stock instructions kept in order", isKept(stock, patched))
    }

    /**
     * A benefit checker shaped like Instagram's: the class holds [PLUS_BENEFIT_ACTIVE], its public
     * instance check answers from a cache, and a private namesake sits beside it. The subscription
     * entry point loads [PLUS_UPSELL_ENTRY] and opens the offer.
     */
    private fun classes(
        checkerPublic: Boolean = true,
        twoCheckers: Boolean = false,
        entryLoads: Boolean = true,
        twoEntries: Boolean = false,
    ): List<ClassDef> {
        val checkBody = """
            const-string v0, "$PLUS_BENEFIT_ACTIVE"
            invoke-static {v0}, Lfixture/Log;->mark(Ljava/lang/String;)V
            const/4 v0, 0x0
            return v0
        """
        val entryBody = """
            const-string v0, "${if (entryLoads) PLUS_UPSELL_ENTRY else "other"}"
            invoke-static {v0}, Lfixture/Log;->mark(Ljava/lang/String;)V
            return-void
        """
        val entryParameters = listOf(FRAGMENT_ACTIVITY, USER_SESSION, "Ljava/lang/String;")
        val checkerMethods = mutableListOf(
            method(checker, "has", listOf("Ljava/lang/String;"), "Z", 1,
                if (checkerPublic) AccessFlags.PUBLIC.value else AccessFlags.PRIVATE.value, checkBody),
            method(checker, "hasQuietly", listOf("Ljava/lang/String;"), "Z", 1,
                AccessFlags.PRIVATE.value, checkBody),
        )
        if (twoCheckers) checkerMethods += method(checker, "hasAgain", listOf("Ljava/lang/String;"), "Z", 1,
            AccessFlags.PUBLIC.value, checkBody)
        val entryMethods = mutableListOf(
            method(entry, "open", entryParameters, "V", 1, AccessFlags.PUBLIC.value, entryBody),
        )
        if (twoEntries) entryMethods += method(entry, "openAgain", entryParameters, "V", 1,
            AccessFlags.PUBLIC.value, entryBody)
        return listOf(classDef(checker, checkerMethods), classDef(entry, entryMethods))
    }

    private fun method(owner: String, name: String, parameters: List<String>, returns: String, registers: Int, flags: Int, body: String): Method {
        val total = registers + (if (AccessFlags.STATIC.isSet(flags)) 0 else 1) + parameters.size
        val mutable = MutableMethod(
            ImmutableMethod(
                owner, name, parameters.map { ImmutableMethodParameter(it, null, null) }, returns, flags, null, null,
                ImmutableMethodImplementation(total, emptyList(), null, null),
            ),
        )
        mutable.addInstructions(0, body.lines().filter { it.isNotBlank() }.joinToString("\n") { it.trim() })
        return ImmutableMethod.of(mutable)
    }

    private fun classDef(type: String, methods: List<Method>): ClassDef =
        ImmutableClassDef(type, AccessFlags.PUBLIC.value or AccessFlags.FINAL.value, "Ljava/lang/Object;", emptyList(), null, null, emptyList(), methods)

    private fun BytecodePatchContext.checker(): Method = mutableClassDefBy(checker).methods.single { it.name == "has" }

    private fun BytecodePatchContext.entry(): Method = mutableClassDefBy(entry).methods.single { it.name == "open" }

    private fun Method.code(): List<Instruction> = implementation?.instructions?.toList().orEmpty()

    private fun Instruction.referenceText(): String? = (this as? ReferenceInstruction)?.reference?.toString()

    /** Whether every stock instruction is still there in order, a goto of any width read as one. */
    private fun isKept(stock: List<Instruction>, patched: List<Instruction>): Boolean {
        val gotos = setOf(Opcode.GOTO, Opcode.GOTO_16, Opcode.GOTO_32)
        fun Instruction.kind() = if (opcode in gotos) Opcode.GOTO else opcode
        val wanted = stock.filter { it.opcode != Opcode.NOP }
        val have = patched.filter { it.opcode != Opcode.NOP }
        var at = 0
        for (instruction in have) {
            if (at < wanted.size && instruction.kind() == wanted[at].kind() &&
                instruction.referenceText() == wanted[at].referenceText()) {
                at++
            }
        }
        return at == wanted.size
    }
}
