package com.example

import com.example.engine.ArenaPhysicsEngine
import com.example.engine.PresetRoutines
import com.example.engine.TrickType
import org.junit.Assert.assertTrue
import org.junit.Test

class ArenaPhysicsEngineTest {

    @Test
    fun aiAutopilotPerformsFlipResetAndScoresGoal() {
        val engine = ArenaPhysicsEngine()
        engine.setRoutine(PresetRoutines.MultiResetStall)

        var gotFlipReset = false
        var gotGoalOrFinisher = false
        val manual = ArenaPhysicsEngine.ManualInputs()

        // Simulate 12 seconds at 60 FPS
        repeat(720) {
            val (_, trick) = engine.step(
                dt = 1f / 60f,
                aiAutopilot = true,
                manualInputs = manual
            )
            if (trick?.type == TrickType.FLIP_RESET) gotFlipReset = true
            if (trick?.type == TrickType.GOLD_SHOT || trick?.type == TrickType.GOAL) {
                gotGoalOrFinisher = true
            }
        }

        assertTrue("AI autopilot should execute at least one Flip Reset", gotFlipReset)
        assertTrue("AI autopilot should execute a Gold Shot or Freestyle Goal", gotGoalOrFinisher)
    }
}
