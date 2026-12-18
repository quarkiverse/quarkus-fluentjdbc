package io.quarkiverse.fluentjdbc.deployment;

import jakarta.inject.Singleton;

import org.codejargon.fluentjdbc.api.FluentJdbc;
import org.codejargon.fluentjdbc.api.ParamSetter;

import io.quarkiverse.fluentjdbc.runtime.FluentJdbcRecorder;
import io.quarkiverse.fluentjdbc.runtime.ObjectMappersProducer;
import io.quarkus.arc.ArcContainer;
import io.quarkus.arc.deployment.AdditionalBeanBuildItem;
import io.quarkus.arc.deployment.SyntheticBeanBuildItem;
import io.quarkus.core.Phase;
import io.quarkus.core.deployment.service.ServiceRegistrar;
import io.quarkus.deployment.annotations.BuildStep;
import io.quarkus.deployment.builditem.FeatureBuildItem;
import io.quarkus.deployment.builditem.nativeimage.ReflectiveClassBuildItem;

public class FluentJdbcProcessor {

    @BuildStep
    FeatureBuildItem feature() {
        return new FeatureBuildItem("fluent-jdbc");
    }

    @BuildStep
    ReflectiveClassBuildItem registerForReflection() {
        return ReflectiveClassBuildItem.builder(
                "io.quarkiverse.fluentjdbc.runtime.FluentJdbcConfig",
                "io.quarkiverse.fluentjdbc.runtime.FluentJdbcConfig$$CMImpl").build();
    }

    @BuildStep
    public AdditionalBeanBuildItem registerBeans() {
        return AdditionalBeanBuildItem.builder()
                .addBeanClass(ParamSetter.class)
                .addBeanClass(ObjectMappersProducer.class)
                .setUnremovable()
                .build();
    }

    @BuildStep
    SyntheticBeanBuildItem registerFluentJdbcProducer(ServiceRegistrar services) {
        services.forService(FluentJdbc.class)
                .require(ArcContainer.class)
                .after(Phase.DATA)
                .onStart((context, container) -> FluentJdbcRecorder.createFluentJdbc(container));
        return SyntheticBeanBuildItem
                .configure(FluentJdbc.class)
                .setRuntimeInit()
                .scope(Singleton.class)
                .unremovable()
                .serviceValue(FluentJdbc.class)
                .done();
    }
}
