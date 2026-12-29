package scamcheck;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class AgentTest {

    private final FakeTexts texts = new FakeTexts();
    private final Agent agent = new Agent(texts);

    @Test
    void greetingSaysItIsAComputerAndWarnsAboutSecrets() {
        assertThat(Agent.GREETING).contains("computer").contains("PIN");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "My bank rang and said move my money to a safe account | safe account",
        "The police said a courier will collect my bank card | card",
        "A man from Microsoft says my computer has a virus | control",
        "They want me to pay with gift cards | gift card",
        "He wants the code they sent to my phone | code",
        "I got a message saying hi mum I lost my phone | pretending to be your child",
        "HMRC said I will be arrested | arrest",
        "I had a text about a parcel, it wants a small fee | link",
        "A man says he can double my bitcoin | invest",
        "I met a man online and he needs money for a flight | met in person",
        "Someone rang from my bank | number",
        "He's coming round to pick my card up this afternoon | collect your card",
        "I've got a letter saying I've won the lottery | prize",
        "They say my electricity will be cut off today unless I pay | cut you off",
        "He wanted to watch my screen while I logged in | control",
        "My granddaughter's been in an accident and they need bail money | relative in trouble"
    })
    void namesTheWarningSignThenAsksIfAnythingHasGone(String said, String expected) {
        Reply reply = agent.hear(said);

        assertThat(reply.text()).containsIgnoringCase(expected).contains("Have you sent any money");
        assertThat(reply.end()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "I've sent them two thousand pounds",
        "I already paid him",
        "I gave him my card details",
        "I told her the code",
        "I opened the app and transferred £500",
        "I didn't pay but I gave them my password",
        "I let him onto my computer",
        "They took two hundred pounds out of my account",
        "Twenty five thousand pounds has gone from my account",
        "All my savings are missing",
        "Someone's emptied my bank account",
        "They've got my card details",
        "They got me to pay four payments of nine hundred",
        "I've been and done it, transferred the lot",
        "I bought three hundred pounds of gift cards and read him the numbers"
    })
    void sendsThemToTheirBankAtOnceIfSomethingHasGone(String said) {
        assertThat(agent.hear(said).text()).contains("159").contains("right now");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "I haven't sent them any money",
        "I never gave him the code",
        "They sent me a text about my bank",
        "I was told to move my money",
        "I nearly paid him",
        "No money has gone from my account",
        "They tried to get me to pay",
        "They haven't got my card details",
        "I was going to pay but it felt wrong",
        "She said if I didn't pay I'd lose the house"
    })
    void doesNotTreatItAsGoneWhenItHasNot(String said) {
        assertThat(agent.hear(said).text()).doesNotContain("right now");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "My PIN is 4 8 2 1",
        "it's four eight two one",
        "the code is 773421",
        "my card number is 4929 1234 5678 9012",
        "double four seven one nine two",
        "my password is sunshine"
    })
    void stopsTheCallerReadingOutASecret(String said) {
        String reply = agent.hear(said).text();

        assertThat(reply).contains("Please stop");
        assertThat(reply).doesNotContain("4821").doesNotContain("773421").doesNotContain("sunshine");
        assertThat(agent.transcript()).noneMatch(line -> line.matches(".*(4 8 2 1|eight|773421|4929|seven|sunshine).*"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "They want £4000 from my bank",
        "He said I owe 12,500 pounds in tax",
        "The call came from 0800 123 4567",
        "They said my password is out of date"
    })
    void doesNotMistakeOtherNumbersForSecrets(String said) {
        assertThat(agent.hear(said).text()).doesNotContain("Please stop");
    }

    @Test
    void doesNotMistakeItWasFineForAPoliceFine() {
        assertThat(agent.hear("I rang them and they told me it was fine").text()).doesNotContain("HMRC");
    }

    @Test
    void aSecretAlreadyGivenAwayIsStillUrgent() {
        assertThat(agent.hear("I told him the code 773421").text()).contains("Please stop").contains("159");
    }

    @Test
    void tellsThemToHangUpWhenTheOtherPersonIsStillWaiting() {
        assertThat(agent.hear("My bank wants me to move my money, he's still on the other line").text())
            .contains("Hang up");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Is it safe?", "So is he genuine?", "Is this real?"})
    void neverSaysSomethingIsSafe(String said) {
        assertThat(agent.hear(said).text()).contains("can't promise");
    }

    @Test
    void adviceIsStillCautiousWhenItCannotTellWhatHappened() {
        assertThat(agent.hear("Someone rang about my windows").text()).contains("Did they ask you for");
        assertThat(agent.hear("I don't really know").text()).contains("treat it as a scam");
    }

    @Test
    void asksOnceMoreThenAssumesTheWorstWhenTheAnswerIsUnclear() {
        agent.hear("My bank rang about a safe account");
        assertThat(agent.hear("Well he was very polite").text()).contains("yes or no");
        assertThat(agent.hear("It was this morning").text()).contains("159");
    }

    @Test
    void wholeCallWithATextToTheFamily() {
        agent.hear("My bank said move my money to a safe account");
        assertThat(agent.hear("No, not yet").text()).contains("159").contains("text");
        assertThat(agent.hear("Yes please").text()).contains("first name");
        assertThat(agent.hear("It's margaret").text()).contains("Margaret").contains("mobile number");
        assertThat(agent.hear("oh double seven double oh nine hundred").text()).contains("didn't catch");
        assertThat(agent.hear("oh double seven double oh nine oh oh one two three").text())
            .contains("0 7 7 0 0, 9 0 0, 1 2 3");
        assertThat(texts.sent).isEmpty();

        Reply last = agent.hear("Yes that's right");

        assertThat(texts.sent).hasSize(1);
        assertThat(texts.sent.getFirst()).startsWith("07700900123:").contains("Margaret");
        assertThat(agent.transcript()).noneMatch(line -> line.contains("7 7 0 0") || line.contains("double"));
        assertThat(last.text()).contains("sent");
        assertThat(last.end()).isTrue();
    }

    @Test
    void sendsNothingWithoutAYes() {
        agent.hear("My bank said move my money to a safe account");
        agent.hear("No");

        Reply last = agent.hear("No thank you");

        assertThat(texts.sent).isEmpty();
        assertThat(last.end()).isTrue();
    }

    @Test
    void sendsNothingWhenTheNumberIsWrong() {
        agent.hear("My bank said move my money to a safe account");
        agent.hear("No");
        agent.hear("Yes");
        agent.hear("Margaret");
        agent.hear("07700 900123");

        assertThat(agent.hear("No that's wrong").text()).contains("mobile number");
        assertThat(texts.sent).isEmpty();
    }

    @Test
    void saysSoWhenTheTextCouldNotBeSent() {
        texts.works = false;
        agent.hear("My bank said move my money to a safe account");
        agent.hear("No");
        agent.hear("Yes");
        agent.hear("Margaret");
        agent.hear("07700 900123");

        assertThat(agent.hear("Yes").text()).contains("couldn't send");
    }

    @Test
    void doesNotOfferATextWhenTextsAreOff() {
        texts.available = false;
        agent.hear("My bank said move my money to a safe account");

        Reply reply = agent.hear("No");

        assertThat(reply.text()).contains("159").doesNotContain("text");
        assertThat(reply.end()).isTrue();
    }

    @Test
    void newBadNewsLaterInTheCallIsStillUrgent() {
        agent.hear("My bank said move my money to a safe account");
        agent.hear("No");

        assertThat(agent.hear("Actually I gave him my card details").text()).contains("159").contains("right now");
    }

    @Test
    void sendsThemTo999WhenSomeoneIsAtTheDoor() {
        assertThat(agent.hear("The man is at my door for the card").text()).contains("999");
    }

    @Test
    void givesSamaritansToSomeoneInDespair() {
        assertThat(agent.hear("I lost it all, I don't want to live").text()).contains("116 123").contains("999");
    }

    @ParameterizedTest
    @ValueSource(strings = {"I don't know", "Not sure", "I might have done", "I didn't realise and I pressed the button",
        "Yes I did not send anything", "No but I gave him my address", "No, I clicked the link"})
    void doesNotTakeAnUnclearAnswerAsNothingLost(String said) {
        agent.hear("My bank said move my money to a safe account");

        assertThat(agent.hear(said).text()).contains("yes or no");
        assertThat(agent.hear(said).text()).contains("To be on the safe side").contains("159");
    }

    @ParameterizedTest
    @ValueSource(strings = {"I did not", "No I have not", "Nothing at all", "Um, no", "Oh no, nothing", "We haven't sent anything", "Not yet"})
    void understandsNo(String said) {
        agent.hear("My bank said move my money to a safe account");

        assertThat(agent.hear(said).text()).contains("you did the right thing").doesNotContain("right now");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Well yes I have", "I did", "I'm afraid so", "Yeah"})
    void understandsYes(String said) {
        agent.hear("My bank said move my money to a safe account");

        assertThat(agent.hear(said).text()).contains("right now");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Please don't", "I'd rather not", "No thanks", "Not really"})
    void takesAPoliteNoAsNoToTheText(String said) {
        agent.hear("My bank said move my money to a safe account");
        agent.hear("No");

        assertThat(agent.hear(said).end()).isTrue();
        assertThat(texts.sent).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Yes but it's the wrong one", "That's not right", "That's not correct", "I don't know", "Hmm"})
    void sendsNothingUnlessTheNumberIsClearlyRight(String said) {
        reachNumberCheck();

        assertThat(agent.hear(said).end()).isFalse();
        assertThat(texts.sent).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"That's correct", "Yes", "That's right", "Correct, thank you"})
    void sendsWhenTheNumberIsClearlyRight(String said) {
        reachNumberCheck();

        agent.hear(said);

        assertThat(texts.sent).hasSize(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Her number is 07700 900123", "Sarah's number is 07700 900123", "oh double seven double oh nine oh oh one two three"})
    void keepsANumberGivenBeforeTheName(String said) {
        agent.hear("My bank said move my money to a safe account");
        agent.hear("No");
        agent.hear("Yes, please tell my daughter");

        assertThat(agent.hear(said).text()).contains("your first name").doesNotContain("Thank you, ");
        assertThat(agent.transcript()).noneMatch(line -> line.contains("900123") || line.contains("double"));
        assertThat(agent.hear("Margaret").text()).contains("0 7 7 0 0, 9 0 0, 1 2 3");

        agent.hear("Yes");

        assertThat(texts.sent).hasSize(1);
        assertThat(texts.sent.getFirst()).startsWith("07700900123:").contains("Margaret");
    }

    @ParameterizedTest
    @ValueSource(strings = {"What?", "Why do you need that", "Sorry?", "Her number is 0770", "She's called Sarah", "Number?"})
    void doesNotTakeAQuestionAsAName(String said) {
        agent.hear("My bank said move my money to a safe account");
        agent.hear("No");
        agent.hear("Yes");

        assertThat(agent.hear(said).text()).contains("first name").doesNotContain("Thank you");
    }

    @ParameterizedTest
    @ValueSource(strings = {"No", "Forget it", "I don't know it"})
    void letsTheCallerChangeTheirMindAboutTheText(String said) {
        agent.hear("My bank said move my money to a safe account");
        agent.hear("No");
        agent.hear("Yes");
        agent.hear("Margaret");

        Reply reply = agent.hear(said);

        assertThat(reply.text()).contains("won't send");
        assertThat(reply.end()).isTrue();
    }

    @Test
    void doesNotAskForTheNumberForever() {
        agent.hear("My bank said move my money to a safe account");
        agent.hear("No");
        agent.hear("Yes");
        agent.hear("Margaret");
        agent.hear("07700");
        agent.hear("07700");

        assertThat(agent.hear("07700").end()).isTrue();
        assertThat(texts.sent).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Pardon?", "Can you repeat that", "What did you say", "Sorry, I didn't catch that", "I don't understand", "What do you mean?", ""})
    void repeatsItself(String said) {
        assertThat(agent.hear(said).text()).isEqualTo(Agent.GREETING);

        String warning = agent.hear("My bank said move my money to a safe account").text();
        assertThat(agent.hear(said).text()).isEqualTo(warning);
    }

    @Test
    void givesTheNextStepBeforeTheCallerGoes() {
        agent.hear("My bank said move my money to a safe account");
        Reply reply = agent.hear("I have to go, bye");

        assertThat(reply.text()).contains("159").doesNotContain("right now");
        assertThat(reply.end()).isTrue();
    }

    @Test
    void isHonestWhenAskedForAPerson() {
        assertThat(agent.hear("Can I speak to a real person").text()).contains("I'm only a computer").contains("159");
    }

    @Test
    void checksWhichNumberTheyUsedWhenTheyHaveAlreadyRungTheBank() {
        assertThat(agent.hear("I gave him my card details but I've already rung my bank").text())
            .contains("If you used the number on your card").contains("159");
    }

    @Test
    void aParcelLeftAtTheDoorIsNotAnEmergency() {
        assertThat(agent.hear("A parcel was left at my door").text()).doesNotContain("999");
    }

    @Test
    void readingOutACodeEarlierIsUrgent() {
        assertThat(agent.hear("They sent me a code and I read it out to him").text()).contains("right now");
    }

    @Test
    void ringsTheFamilyOnlyAfterTheCallerSaysYes() {
        Agent withRing = new Agent(texts, StoryReader.NONE, true);
        reachNumberCheck(withRing);

        Reply question = withRing.hear("Yes that's right");
        assertThat(question.text()).contains("ring them now");
        assertThat(question.ring()).isNull();

        Reply reply = withRing.hear("Yes please");
        assertThat(reply.ring()).isEqualTo(new Reply.Family("Margaret", "07700900123"));
        assertThat(reply.end()).isTrue();
        assertThat(texts.sent).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"No thanks", "No, just text them"})
    void textsInsteadWhenTheCallerWouldRatherNotRing(String said) {
        Agent withRing = new Agent(texts, StoryReader.NONE, true);
        reachNumberCheck(withRing);
        withRing.hear("Yes");

        Reply reply = withRing.hear(said);

        assertThat(reply.ring()).isNull();
        assertThat(texts.sent).hasSize(1);
    }

    @Test
    void doesNotKeepTheCallerFromTheirBankByRingingTheFamily() {
        Agent withRing = new Agent(texts, StoryReader.NONE, true);
        withRing.hear("I gave him my card details");
        withRing.hear("Yes");
        withRing.hear("Margaret");
        withRing.hear("07700 900123");

        Reply reply = withRing.hear("Yes");

        assertThat(reply.ring()).isNull();
        assertThat(reply.end()).isTrue();
        assertThat(texts.sent).hasSize(1);
    }

    @Test
    void theModelNamesAScamTheRulesMiss() {
        Agent withModel = new Agent(texts, story -> new StoryReader.Reading(ScamType.PRIZE, false, "That sounds confusing."), false);

        assertThat(withModel.hear("A lady says there is something waiting for me").text())
            .startsWith("That sounds confusing.").contains("very common scam").contains("Have you sent any money");
    }

    @Test
    void theModelCannotReplaceAScamTheRulesFound() {
        Agent withModel = new Agent(texts, story -> new StoryReader.Reading(ScamType.PRIZE, false, ""), false);

        assertThat(withModel.hear("My bank said move my money to a safe account").text()).contains("safe account");
    }

    @Test
    void theModelCanRaiseTheAlarmButNotCallItOff() {
        Agent worried = new Agent(texts, story -> new StoryReader.Reading(null, true, ""), false);
        assertThat(worried.hear("He has the lot now, my whole pension").text()).contains("159").contains("right now");

        Agent relaxed = new Agent(texts, story -> StoryReader.NOTHING, false);
        assertThat(relaxed.hear("I already paid him").text()).contains("right now");
    }

    @ParameterizedTest
    @ValueSource(strings = {"My PIN is 4 8 2 1", "He rang from 0800 123 4567", "it was oh eight hundred one two three four"})
    void neverShowsTheModelASecretOrALongNumber(String said) {
        List<String> shown = new ArrayList<>();
        Agent withModel = new Agent(texts, story -> {
            shown.add(story);
            return StoryReader.NOTHING;
        }, false);

        withModel.hear(said);

        assertThat(shown).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"That sounds perfectly safe.", "It is genuine.", "Did you ring them?", "Ring 0800 123.", "Don\u2019t worry about it.",
        "Give them your card.", "It's not a scam."})
    void dropsModelWordsThatCouldMislead(String words) {
        assertThat(new StoryReader.Reading(null, false, words).kindWords()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "Oh god, they've taken everything",
        "My savings, all of it, it's gone",
        "I've lost all my savings",
        "They've cleaned me out",
        "He stole the lot",
        "They've taken nearly everything",
        "They've had four grand off me",
        "They emptied it, every penny",
        "I topped up fifty pounds"
    })
    void hearsThatEverythingHasGone(String said) {
        assertThat(agent.hear(said).text()).contains("159").contains("right now");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "He's gone now",
        "I haven't lost anything",
        "I haven't lost my savings",
        "There's no money missing",
        "I topped up my phone",
        "They want me to top up first",
        "I nearly lost everything",
        "I'm waiting for something I ordered and it hasn't arrived",
        "My son will go mad, he won't let me forget it",
        "The text has gone, I deleted it"
    })
    void goneDoesNotAlwaysMeanMoney(String said) {
        assertThat(agent.hear(said).text()).doesNotContain("right now");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "They sent me too much money by mistake and want it back | paid by mistake",
        "They overpaid me and want the difference | paid by mistake",
        "A lady from the council says I am due a tax refund | refund",
        "Amazon rang saying my account was charged | charge"
    })
    void namesMoreScams(String said, String expected) {
        assertThat(agent.hear(said).text()).containsIgnoringCase(expected).contains("Have you sent any money");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "He said he will kill me if I don't pay",
        "They're threatening to hurt my family",
        "He says he'll come round and beat me up"
    })
    void sendsThemTo999WhenTheyAreThreatened(String said) {
        assertThat(agent.hear(said).text()).contains("999");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "They are in my computer right now moving the mouse | control",
        "He said he'll send my pictures to everyone if I don't pay | pictures",
        "He said I'd won something and need to pay a fee | prize",
        "Someone offered to move my pension to get a better return | invest",
        "Octopus said I'm owed a refund | refund"
    })
    void namesScamsFromDifficultCalls(String said, String expected) {
        assertThat(agent.hear(said).text()).containsIgnoringCase(expected).contains("Have you sent any money");
    }

    @Test
    void goodsThatNeverCameMeanMoneyHasGone() {
        assertThat(agent.hear("I bought concert tickets online and they never came").text()).contains("right now");
    }

    @Test
    void understandsAScottishNo() {
        agent.hear("The bank phoned me");

        assertThat(agent.hear("Naw").text()).contains("Good, you did the right thing");
    }

    @Test
    void doesNotTakeYepAsAName() {
        askForAText();

        assertThat(agent.hear("Yep").text()).contains("What is your first name");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Hello? Hello?", "Can you hear me?", "Are you still there?"})
    void repeatsItselfWhenTheLineIsBad(String said) {
        String asked = agent.hear("Someone rang from my bank").text();

        assertThat(agent.hear(said).text()).isEqualTo(asked);
    }

    @Test
    void doesNotMissAStoryThatStartsWithCanYouHearMe() {
        assertThat(agent.hear("Can you hear me? A man rang from my bank").text()).contains("Have you sent any money");
    }

    @Test
    void yeahSoIsNotAYes() {
        agent.hear("Something odd happened");
        agent.hear("Not sure");

        assertThat(agent.hear("Yeah, so basically this bloke rang").text()).contains("yes or no");
    }

    @Test
    void listensWhenTheStoryComesLate() {
        agent.hear("What's the weather like?");
        agent.hear("Can you order me a pizza?");

        assertThat(agent.hear("Ok fine, the police said a courier will collect my card").text())
            .contains("never send someone to collect").contains("Have you sent any money");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Actually no, don't text them", "I've changed my mind", "Please don't ring them"})
    void doesNotTakeAChangeOfMindAsAName(String said) {
        askForAText();

        assertThat(agent.hear(said).text()).contains("I won't send a text");
        assertThat(texts.sent).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "Oh double seven double oh nine hundred one two three",
        "07700 nine hundred and one two three"
    })
    void understandsHundredsInAPhoneNumber(String said) {
        askForAText();
        agent.hear("Tom");

        assertThat(agent.hear(said).text()).contains("0 7 7 0 0, 9 0 0, 1 2 3");
    }

    @Test
    void takesACorrectedNumberStraightAway() {
        askForAText();
        agent.hear("Ali");
        agent.hear("07700 900111");

        assertThat(agent.hear("No, it's 07700 900222").text()).contains("0 7 7 0 0, 9 0 0, 2 2 2").contains("Is that right?");
        assertThat(texts.sent).isEmpty();
        assertThat(String.join(" ", agent.transcript())).doesNotContain("900222").doesNotContain("9 0 0");
    }

    @Test
    void aSpokenCorrectionIsNotASecret() {
        reachNumberCheck();

        assertThat(agent.hear("No, it's 07700 nine hundred two two two").text()).doesNotContain("Please stop").contains("2 2 2");
    }

    @Test
    void aYesWithADifferentNumberIsNotAYes() {
        reachNumberCheck();

        assertThat(agent.hear("Yes, it's 07700 900222").text()).contains("2 2 2").contains("Is that right?");
        assertThat(texts.sent).isEmpty();
    }

    @Test
    void explainsThatItNeedsAMobile() {
        askForAText();
        agent.hear("Ali");

        assertThat(agent.hear("0131 496 0123").text()).contains("landline");
        assertThat(agent.hear("That's all I have").text()).contains("I won't send a text");
    }

    private void askForAText() {
        agent.hear("I had a text about a parcel");
        agent.hear("No");
        agent.hear("Yes please");
    }

    private static void reachNumberCheck(Agent agent) {
        agent.hear("My bank said move my money to a safe account");
        agent.hear("No");
        agent.hear("Yes");
        agent.hear("Margaret");
        agent.hear("07700 900123");
    }

    private void reachNumberCheck() {
        agent.hear("My bank said move my money to a safe account");
        agent.hear("No");
        agent.hear("Yes");
        agent.hear("Margaret");
        agent.hear("07700 900123");
    }

    private static class FakeTexts implements TextSender {
        final List<String> sent = new ArrayList<>();
        boolean available = true;
        boolean works = true;

        @Override
        public boolean available() {
            return available;
        }

        @Override
        public boolean send(String mobile, String message) {
            if (works) {
                sent.add(mobile + ": " + message);
            }
            return works;
        }
    }
}
