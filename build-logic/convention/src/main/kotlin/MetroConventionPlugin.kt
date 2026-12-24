import dev.zacsweers.metro.gradle.ExperimentalMetroGradleApi
import dev.zacsweers.metro.gradle.MetroPluginExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

class MetroConventionPlugin : Plugin<Project> {
    @OptIn(ExperimentalMetroGradleApi::class)
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("dev.zacsweers.metro")

            extensions.configure<MetroPluginExtension> {
                generateContributionProviders.set(true)
                enableCircuitCodegen.set(true)
            }
        }
    }
}
