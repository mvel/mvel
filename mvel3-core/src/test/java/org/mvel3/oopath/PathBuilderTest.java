package org.mvel3.oopath;

import org.junit.jupiter.api.Test;
import org.mvel3.units.BaseTuple;
import org.mvel3.units.Function1;
import org.mvel3.units.Function2;
import org.mvel3.units.Predicate1;
import org.mvel3.units.Predicate2;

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
                .path(Hospital::departments)
                .<Department>select()
                .toList(sampleHospital());

        assertThat(results).extracting(Department::name)
                .containsExactly("Cardiology", "Neurology");
    }

    @Test
    void twoStepNavigation() {
        List<Team> results = OOPath.<Hospital>query()
                .path(Hospital::departments)
                .path(Department::teams)
                .<Team>select()
                .toList(sampleHospital());

        assertThat(results).extracting(Team::name)
                .containsExactly("Alpha", "Beta");
    }

    @Test
    void threeStepNavigationWithFilter() {
        List<Doctor> results = OOPath.<Hospital>query()
                .path(Hospital::departments)
                .path(Department::teams)
                .path(Team::members)
                .<Doctor>select()
                .where(d -> d.salary() > 130000)
                .toList(sampleHospital());

        assertThat(results).extracting(Doctor::name)
                .containsExactly("Dr. Smith", "Dr. Wilson");
    }

    @Test
    void selectWithTypeWitness() {
        List<Doctor> results = OOPath.<Hospital>query()
                .path(Hospital::departments)
                .path(Department::teams)
                .path(Team::members)
                .<Doctor>select()
                .toList(sampleHospital());

        assertThat(results).extracting(Doctor::name)
                .containsExactly("Dr. Smith", "Dr. Jones", "Dr. Wilson");
    }

    @Test
    void filterAtIntermediateStep() {
        List<Doctor> results = OOPath.<Hospital>query()
                .path(Hospital::departments)
                .filter(d -> d.budget() > 400000)
                .path(Department::teams)
                .path(Team::members)
                .<Doctor>select()
                .toList(sampleHospital());

        assertThat(results).extracting(Doctor::name)
                .containsExactly("Dr. Smith", "Dr. Jones");
    }

    // --- Inline filter on path() ---

    @Test
    void pathWithInlineFilter() {
        List<Doctor> results = OOPath.<Hospital>query()
                .path(Hospital::departments, (Predicate1<Department>) d -> d.budget() > 400000)
                .path(Department::teams)
                .path(Team::members)
                .<Doctor>select()
                .toList(sampleHospital());

        assertThat(results).extracting(Doctor::name)
                .containsExactly("Dr. Smith", "Dr. Jones");
    }

    // --- pathArray ---

    record Clinic(String name, Doctor[] staff) {}

    @Test
    void pathArrayTraversal() {
        var clinic = new Clinic("Downtown", new Doctor[]{
                new Doctor("Dr. A", 100000, true),
                new Doctor("Dr. B", 200000, false)
        });

        List<Doctor> results = OOPath.<Clinic>query()
                .pathArray((Function1<Clinic, Doctor[]>) Clinic::staff)
                .<Doctor>select()
                .toList(clinic);

        assertThat(results).extracting(Doctor::name)
                .containsExactly("Dr. A", "Dr. B");
    }

    @Test
    void pathArrayWithNullReturnsEmpty() {
        var clinic = new Clinic("Empty", null);

        List<Doctor> results = OOPath.<Clinic>query()
                .pathArray((Function1<Clinic, Doctor[]>) Clinic::staff)
                .<Doctor>select()
                .toList(clinic);

        assertThat(results).isEmpty();
    }

    // --- pathSingle ---

    record Wrapper(Doctor doctor) {}

    @Test
    void pathSingleTraversal() {
        var wrapper = new Wrapper(new Doctor("Dr. Solo", 150000, true));

        List<Doctor> results = OOPath.<Wrapper>query()
                .pathSingle((Function1<Wrapper, Doctor>) Wrapper::doctor)
                .<Doctor>select()
                .toList(wrapper);

        assertThat(results).extracting(Doctor::name)
                .containsExactly("Dr. Solo");
    }

    @Test
    void pathSingleNullReturnsEmpty() {
        var wrapper = new Wrapper(null);

        List<Doctor> results = OOPath.<Wrapper>query()
                .pathSingle((Function1<Wrapper, Doctor>) Wrapper::doctor)
                .<Doctor>select()
                .toList(wrapper);

        assertThat(results).isEmpty();
    }

    // --- Cross-step context ---

    @Test
    void crossStepContextFilter() {
        List<Doctor> results = OOPath.<Hospital>query()
                .path(Hospital::departments)
                .path(Department::teams)
                .path(Team::members)
                .filter((Predicate2<Doctor, BaseTuple>)
                        (doctor, ctx) -> doctor.salary() > ((Department) ctx.get(0)).budget() * 0.3)
                .<Doctor>select()
                .toList(sampleHospital());

        // Dr. Wilson (180k) > Neurology budget (300k) * 0.3 = 90k ✓
        // Dr. Smith (150k) > Cardiology budget (500k) * 0.3 = 150k ✗ (equal, not greater)
        // Dr. Jones (120k) > Cardiology budget (500k) * 0.3 = 150k ✗
        assertThat(results).extracting(Doctor::name)
                .containsExactly("Dr. Wilson");
    }

    // --- Terminal fn() ---

    record DeptDoctor(String deptName, String doctorName) {}

    @Test
    void fnTerminalMapsLeafWithContext() {
        List<DeptDoctor> results = OOPath.<Hospital>query()
                .path(Hospital::departments)
                .path(Department::teams)
                .path(Team::members)
                .fn((Function2<Doctor, BaseTuple, DeptDoctor>)
                        (doctor, ctx) -> new DeptDoctor(
                                ((Department) ctx.get(0)).name(),
                                doctor.name()))
                .toList(sampleHospital());

        assertThat(results).extracting(DeptDoctor::deptName, DeptDoctor::doctorName)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("Cardiology", "Dr. Smith"),
                        org.assertj.core.groups.Tuple.tuple("Cardiology", "Dr. Jones"),
                        org.assertj.core.groups.Tuple.tuple("Neurology", "Dr. Wilson"));
    }

    @Test
    void fnWithWhereFiltersProjectedType() {
        record DeptDoctorSalary(String deptName, String doctorName, int salary) {}

        List<DeptDoctorSalary> results = OOPath.<Hospital>query()
                .path(Hospital::departments)
                .path(Department::teams)
                .path(Team::members)
                .fn((Function2<Doctor, BaseTuple, DeptDoctorSalary>)
                        (doctor, ctx) -> new DeptDoctorSalary(
                                ((Department) ctx.get(0)).name(),
                                doctor.name(), doctor.salary()))
                .where(dd -> dd.salary() > 130000)
                .toList(sampleHospital());

        assertThat(results).extracting(DeptDoctorSalary::doctorName)
                .containsExactly("Dr. Smith", "Dr. Wilson");
    }

    // --- Filter composition ---

    @Test
    void filterComposesWithInlineFilterViaAnd() {
        List<Doctor> results = OOPath.<Hospital>query()
                .path(Hospital::departments)
                .path(Department::teams)
                .path(Team::members, (Predicate1<Doctor>) Doctor::active)
                .filter(d -> d.salary() > 130000)
                .<Doctor>select()
                .toList(sampleHospital());

        assertThat(results).extracting(Doctor::name)
                .containsExactly("Dr. Smith", "Dr. Wilson");
    }

    // --- Null traversal ---

    @Test
    void nullIterableTraversalProducesEmptyResult() {
        record Container(List<String> items) {}
        var empty = new Container(null);

        List<String> results = OOPath.<Container>query()
                .path(Container::items)
                .<String>select()
                .toList(empty);

        assertThat(results).isEmpty();
    }
}
