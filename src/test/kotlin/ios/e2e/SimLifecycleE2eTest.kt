package ios.e2e

import ios.e2e.E2e.check
import ios.e2e.E2e.eventually
import ios.e2e.E2e.expect
import ios.e2e.E2e.expectEventually
import ios.e2e.E2e.sh
import ios.e2e.E2e.store
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.MethodOrderer
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestMethodOrder
import org.junit.jupiter.api.TestInstance
import org.junit.jupiter.api.Order

/** Steps 5-9: targets, device info and the simulator lifecycle, on a throwaway simulator so the E2E one stays booted. */
@Tag("ios-e2e")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation::class)
class SimLifecycleE2eTest {
    private val tmpName = "ADBugger E2E tmp"
    private val cloneName = "ADBugger E2E tmp clone"
    private var tmp: String? = null

    @BeforeAll
    fun setup() {
        E2e.requireSimulator()
        E2e.prepareStore()
        listOf(tmpName, cloneName).forEach { name -> E2e.simulatorNamed(name)?.let { sh("xcrun simctl delete $it") } }
    }

    @Test @Order(1)
    fun targets() = check("S05-targets", "List iOS targets", "refreshIosTargets", "E2E simulator listed as a booted simulator") {
        val target = store.state.ios.targets.first { it.udid == E2e.udid }
        expect(target.isSimulator && target.isBooted) { "Not a booted simulator: $target" }
        "${target.name} ${target.osVersion} ${target.state}"
    }

    @Test @Order(2)
    fun selection() = check("S06-selection", "Target selection", "onIosTargetClick", "Only the E2E simulator is selected") {
        store.onIosTargetClick(E2e.udid, true)
        expect(store.state.ios.selected == listOf(E2e.udid)) { "selected=${store.state.ios.selected}" }
        "selected=${store.state.ios.selected}"
    }

    @Test @Order(3)
    fun deviceInfo() = check("S07-info", "Device info", "loadIosInfo", "Properties contain the simulator udid or name") {
        val target = store.state.ios.targets.first { it.udid == E2e.udid }
        store.loadIosInfo(target)
        expectEventually(message = { "No info loaded" }) { store.state.ios.info[target.udid]?.properties?.isNotEmpty() == true }
        val info = store.state.ios.info.getValue(target.udid)
        "${info.summary.size} summary rows, ${info.properties.size} properties"
    }

    @Test @Order(4)
    fun createSimulator() = check("S09-create", "Create simulator", "createIosSimulator then simctl list", "A new Shutdown simulator exists") {
        store.refreshIosSimulators()
        val type = "com.apple.CoreSimulator.SimDeviceType.iPhone-17-Pro"
        val runtime = sh("xcrun simctl list runtimes -j | python3 -c \"import json,sys;print([r['identifier'] for r in json.load(sys.stdin)['runtimes'] if r['platform']=='iOS' and r['isAvailable']][-1])\"").second
        store.createIosSimulator(tmpName, type, runtime)
        expectEventually(message = { "Simulator not created" }) { E2e.simulatorNamed(tmpName) != null }
        tmp = E2e.simulatorNamed(tmpName)
        expect(E2e.simulators()[tmp]?.second == "Shutdown") { "state=${E2e.simulators()[tmp]}" }
        "created $tmp"
    }

    @Test @Order(5)
    fun boot() = check("S08-boot", "Boot simulator", "bootIosSimulator then simctl list", "State becomes Booted") {
        E2e.waitIdle()
        store.bootIosSimulator(tmp!!)
        expectEventually(60_000, { "state=${E2e.simulators()[tmp]}" }) { E2e.simulators()[tmp]?.second == "Booted" }
        "Booted"
    }

    @Test @Order(6)
    fun shutdown() = check("S08-shutdown", "Shut down simulator", "shutdownIosSimulator", "State becomes Shutdown") {
        E2e.waitIdle()
        store.shutdownIosSimulator(tmp!!)
        expectEventually(60_000, { "state=${E2e.simulators()[tmp]}" }) { E2e.simulators()[tmp]?.second == "Shutdown" }
        "Shutdown"
    }

    @Test @Order(7)
    fun erase() = check("S08-erase", "Erase simulator", "install marker file, eraseIosSimulator", "Data directory is reset") {
        E2e.waitIdle()
        sh("xcrun simctl boot $tmp")
        val data = "${System.getProperty("user.home")}/Library/Developer/CoreSimulator/Devices/$tmp/data/Documents/e2e-marker.txt"
        sh("mkdir -p \"\$(dirname '$data')\" && echo x > '$data'")
        expect(java.io.File(data).exists()) { "marker not created" }
        store.eraseIosSimulator(tmp!!)
        expectEventually(60_000, { "marker still exists" }) { !java.io.File(data).exists() && E2e.simulators()[tmp]?.second == "Shutdown" }
        "marker removed"
    }

    @Test @Order(8)
    fun clone() = check("S09-clone", "Clone simulator", "cloneIosSimulator", "A clone with the new name exists") {
        E2e.waitIdle()
        store.cloneIosSimulator(tmp!!, cloneName)
        expectEventually(60_000, { "clone not found" }) { E2e.simulatorNamed(cloneName) != null }
        "clone ${E2e.simulatorNamed(cloneName)}"
    }

    @Test @Order(9)
    fun delete() = check("S09-delete", "Delete simulator", "deleteIosSimulator for both", "Both simulators are gone") {
        E2e.waitIdle()
        store.deleteIosSimulator(E2e.simulatorNamed(cloneName)!!)
        E2e.waitIdle()
        store.deleteIosSimulator(tmp!!)
        expectEventually(60_000, { "still listed: ${E2e.simulators().values}" }) {
            E2e.simulatorNamed(tmpName) == null && E2e.simulatorNamed(cloneName) == null
        }
        "deleted"
    }

    @Test @Order(10)
    fun simulatorsPage() = check("S08-list", "Simulators page list", "refreshIosSimulators", "Simulator list includes the E2E simulator") {
        store.refreshIosSimulators()
        expectEventually(message = { "not listed" }) { store.state.ios.simulators.any { it.udid == E2e.udid } }
        "${store.state.ios.simulators.size} simulators"
    }
}
