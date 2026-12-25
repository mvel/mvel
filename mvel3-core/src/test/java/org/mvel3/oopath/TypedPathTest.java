package org.mvel3.oopath;

import org.junit.jupiter.api.Test;
import org.mvel3.units.Function1;
import org.mvel3.units.Function2;
import org.mvel3.units.Function3;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TypedPathTest {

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

    // --- Basic countdown with fn() ---


    @SuppressWarnings("unchecked")
    private static <A, B> Function1 fn1(Function1<A, B> f) {return f;}

    @Test
    void path3FnReceivesAllThreeTypes() {
        record DeptTeamDoctor(String dept, String team, String doctor) {}

        List<DeptTeamDoctor> results = OOPath.<Hospital>query()
                .<Department, Team, Doctor>path3()
                .path(fn1(Hospital::departments))
                .path(fn1(Department::teams))
                .path(fn1(Team::members))
                .fn((Function3<Department, Team, Doctor, DeptTeamDoctor>)
                        (dept, team, doctor) -> new DeptTeamDoctor(
                                dept.name(), team.name(), doctor.name()))
                .toList(sampleHospital());

        assertThat(results).containsExactly(
                new DeptTeamDoctor("Cardiology", "Alpha", "Dr. Smith"),
                new DeptTeamDoctor("Cardiology", "Alpha", "Dr. Jones"),
                new DeptTeamDoctor("Neurology", "Beta", "Dr. Wilson"));
    }

    // --- path2: simplest arity ---

    @Test
    void path2FnReceivesBothTypes() {
        record DeptDoctor(String dept, String doctor) {}

        List<DeptDoctor> results = OOPath.<Hospital>query()
                .<Department, Doctor>path2()
                .path(fn1(Hospital::departments))
                .path(fn1((Department d) -> d.teams().stream()
                        .flatMap(t -> t.members().stream()).toList()))
                .fn((Function2<Department, Doctor, DeptDoctor>)
                        (dept, doctor) -> new DeptDoctor(dept.name(), doctor.name()))
                .toList(sampleHospital());

        assertThat(results).extracting(DeptDoctor::dept, DeptDoctor::doctor)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("Cardiology", "Dr. Smith"),
                        org.assertj.core.groups.Tuple.tuple("Cardiology", "Dr. Jones"),
                        org.assertj.core.groups.Tuple.tuple("Neurology", "Dr. Wilson"));
    }

    // --- select() on countdown ---

    @Test
    void path3SelectReturnsLastDeclaredType() {
        List<Doctor> results = OOPath.<Hospital>query()
                .<Department, Team, Doctor>path3()
                .path(fn1(Hospital::departments))
                .path(fn1(Department::teams))
                .path(fn1(Team::members))
                .<Doctor>select()
                .toList(sampleHospital());

        assertThat(results).extracting(Doctor::name)
                .containsExactly("Dr. Smith", "Dr. Jones", "Dr. Wilson");
    }

    // --- filter on countdown ---

    @Test
    void filterOnCountdownStep() {
        List<Doctor> results = OOPath.<Hospital>query()
                .<Department, Team, Doctor>path3()
                .path(fn1(Hospital::departments))
                .filter(d -> ((Department) d).budget() > 400000)
                .path(fn1(Department::teams))
                .path(fn1(Team::members))
                .<Doctor>select()
                .toList(sampleHospital());

        assertThat(results).extracting(Doctor::name)
                .containsExactly("Dr. Smith", "Dr. Jones");
    }

    // --- pathArray on countdown ---

    record Clinic(String name, Doctor[] staff) {}

    @Test
    void pathArrayOnCountdown() {
        var clinic = new Clinic("Downtown", new Doctor[]{
                new Doctor("Dr. A", 100000, true),
                new Doctor("Dr. B", 200000, false)
        });

        List<String> results = OOPath.<Clinic>query()
                .<Doctor, Doctor>path2()
                .pathArray(fn1((Clinic c) -> c.staff()))
                .path(fn1((Doctor d) -> d.active() ? List.of(d) : List.of()))
                .fn((Function2<Doctor, Doctor, String>)
                        (first, second) -> second.name())
                .toList(clinic);

        assertThat(results).containsExactly("Dr. A");
    }

    // --- pathSingle on countdown ---

    record Wrapper(Doctor doctor) {}

    @Test
    void pathSingleOnCountdown() {
        var wrapper = new Wrapper(new Doctor("Dr. Solo", 150000, true));

        List<String> results = OOPath.<Wrapper>query()
                .<Doctor, String>path2()
                .pathSingle(fn1((Wrapper w) -> w.doctor()))
                .path(fn1((Doctor d) -> List.of(d.name())))
                .fn((Function2<Doctor, String, String>)
                        (doctor, name) -> doctor.salary() + ": " + name)
                .toList(wrapper);

        assertThat(results).containsExactly("150000: Dr. Solo");
    }

    // --- Parity with step-by-step builder ---

    @Test
    void countdownAndStepByStepProduceSameResults() {
        Hospital hospital = sampleHospital();

        List<Doctor> stepByStep = OOPath.<Hospital>query()
                .path(Hospital::departments)
                .path(Department::teams)
                .path(Team::members)
                .<Doctor>select()
                .toList(hospital);

        List<Doctor> countdown = OOPath.<Hospital>query()
                .<Department, Team, Doctor>path3()
                .path(fn1(Hospital::departments))
                .path(fn1(Department::teams))
                .path(fn1(Team::members))
                .<Doctor>select()
                .toList(hospital);

        assertThat(countdown).isEqualTo(stepByStep);
    }

    // --- fn() cross-step access (the whole point) ---

    @Test
    void fnCrossStepAccessDemonstratesTypeSafety() {
        List<String> results = OOPath.<Hospital>query()
                .<Department, Team, Doctor>path3()
                .path(fn1(Hospital::departments))
                .path(fn1(Department::teams))
                .path(fn1(Team::members))
                .fn((Function3<Department, Team, Doctor, String>)
                        (dept, team, doctor) ->
                                dept.name() + "/" + team.name() + "/" + doctor.name())
                .toList(sampleHospital());

        assertThat(results).containsExactly(
                "Cardiology/Alpha/Dr. Smith",
                "Cardiology/Alpha/Dr. Jones",
                "Neurology/Beta/Dr. Wilson");
    }

    // --- fn() with where() post-filter ---

    @Test
    void fnWithWhereFiltersProjectedResult() {
        record DeptDoctor(String dept, String doctor, int salary) {}

        List<DeptDoctor> results = OOPath.<Hospital>query()
                .<Department, Team, Doctor>path3()
                .path(fn1(Hospital::departments))
                .path(fn1(Department::teams))
                .path(fn1(Team::members))
                .fn((Function3<Department, Team, Doctor, DeptDoctor>)
                        (dept, team, doctor) ->
                                new DeptDoctor(dept.name(), doctor.name(), doctor.salary()))
                .where(dd -> dd.salary() > 130000)
                .toList(sampleHospital());

        assertThat(results).extracting(DeptDoctor::doctor)
                .containsExactly("Dr. Smith", "Dr. Wilson");
    }
}
