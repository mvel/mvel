package org.mvel3.oopath;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PathBuilderTest {

    record Hospital(String name, List<Department> departments) {}
    record Department(String name, int budget, List<Team> teams) {}
    record Team(String name, List<Doctor> members) {}
    record Doctor(String name, int salary, boolean active) {}

    private Hospital sampleHospital() {
        return new Hospital("General", List.of(
                new Department("Cardiology", 500000, List.of(
                        new Team("Alpha", List.of(
                                new Doctor("Dr. Smith", 150000, true),
                                new Doctor("Dr. Jones", 120000, false)
                        ))
                )),
                new Department("Neurology", 300000, List.of(
                        new Team("Beta", List.of(
                                new Doctor("Dr. Wilson", 180000, true)
                        ))
                ))
        ));
    }

    @Test
    void singleStepNavigation() {
        List<Department> results = OOPath.<Hospital>query()
                .step(Hospital::departments)
                .<Department>select()
                .toList(sampleHospital());

        assertThat(results).extracting(Department::name)
                .containsExactly("Cardiology", "Neurology");
    }

    @Test
    void twoStepNavigation() {
        List<Team> results = OOPath.<Hospital>query()
                .step(Hospital::departments)
                .step(Department::teams)
                .<Team>select()
                .toList(sampleHospital());

        assertThat(results).extracting(Team::name)
                .containsExactly("Alpha", "Beta");
    }

    @Test
    void threeStepNavigationWithFilter() {
        List<Doctor> results = OOPath.<Hospital>query()
                .step(Hospital::departments)
                .step(Department::teams)
                .step(Team::members)
                .<Doctor>select()
                .where(d -> d.salary() > 130000)
                .toList(sampleHospital());

        assertThat(results).extracting(Doctor::name)
                .containsExactly("Dr. Smith", "Dr. Wilson");
    }

    @Test
    void selectWithTypeWitness() {
        List<Doctor> results = OOPath.<Hospital>query()
                .step(Hospital::departments)
                .step(Department::teams)
                .step(Team::members)
                .<Doctor>select()
                .toList(sampleHospital());

        assertThat(results).extracting(Doctor::name)
                .containsExactly("Dr. Smith", "Dr. Jones", "Dr. Wilson");
    }

    @Test
    void filterAtIntermediateStep() {
        List<Doctor> results = OOPath.<Hospital>query()
                .step(Hospital::departments)
                .filter(d -> d.budget() > 400000)
                .step(Department::teams)
                .step(Team::members)
                .<Doctor>select()
                .toList(sampleHospital());

        assertThat(results).extracting(Doctor::name)
                .containsExactly("Dr. Smith", "Dr. Jones");
    }
}
