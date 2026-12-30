# Вторая часть сюжета cld_kingdoms (ответы 45-52 анкеты механик): главы 6-10 каждого народа, концовки, сценки, библиотека.
# Читается из make_lang.py после story_text.py. В текстах глав: %1$s поселение разговора, %2$s цель главы, %3$s держава.
STORY2 = {
    # Север: оттепель
    'story.north.6.title': ('Талая вода', 'Meltwater'),
    'story.north.6.intro': (
        'С того дня, как осколок подняли из-подо льда, ледник пошёл назад. Радоваться рано: талая вода идёт по старым руслам прямо под наши стены. '
        'Нужны запруды, а камня на них нет: всё ушло на очаги. Принеси в %1$s булыжника, сколько поднимешь. Зиму мы пережили, теперь надо пережить весну.',
        'Since the day the shard was lifted from under the ice, the glacier has been retreating. It is too early to rejoice: meltwater runs down the old beds straight under our walls. '
        'We need dams and have no stone for them: it all went into the hearths. Bring cobblestone to %1$s, as much as you can lift. We outlived the winter, now we must outlive the spring.'),
    'story.north.6.outro': (
        'Запруды держат. Старики смотрят на воду и молчат: они не помнят, чтобы здесь что-то текло. А дети уже пускают по ручью щепки.',
        'The dams hold. The old men look at the water and say nothing: they do not remember anything flowing here. And the children already float chips down the stream.'),
    'story.north.7.title': ('Что спало во льду', 'What slept in the ice'),
    'story.north.7.intro': (
        'Лёд отдаёт не только воду. Из-под отступившего края вышло то, что вмёрзло туда в ночь Раскола, и оно голодное. Дозор нашёл их лёжку. '
        'Место в журнале. Выжги её, пока они не дошли до хуторов.',
        'The ice gives back more than water. From under its retreating edge came what froze there on the night of the Sundering, and it is hungry. The watch has found their den. '
        'The place is in your journal. Burn it out before they reach the farmsteads.'),
    'story.north.7.outro': (
        'Тихо стало. Дозорные принесли оттуда щит со старым клеймом: это были люди старой столицы. Мы сожгли их по обычаю. Пусть хоть теперь согреются.',
        'It is quiet now. The watchmen brought back a shield with an old brand: they were people of the old capital. We burned them by custom. Let them be warm at last.'),
    'story.north.8.title': ('Слово ярлам', 'Word to the jarls'),
    'story.north.8.intro': (
        'Пора звать тинг. Отнеси письмо в %2$s: пусть ярлы съедутся и решат, что делать с землёй, которую отдаёт лёд. Отдай любому из тамошних. '
        'И слушай, что там говорят: твой голос на тинге тоже спросят.',
        'It is time to call the Thing. Take a letter to %2$s: let the jarls gather and decide what to do with the land the ice gives back. Hand it to anyone there. '
        'And listen to what they say: your voice will be asked at the Thing as well.'),
    'story.north.8.outro': (
        'Тинг собрался и раскололся надвое. Одни хотят идти на открывшуюся землю и ставить новые дворы. Другие говорят: лёд вернётся, надо держаться старых стен и копить. '
        'Тебя слушают обе стороны. Скажи слово.',
        'The Thing gathered and split in two. Some want to go onto the opened land and raise new farms. Others say the ice will return, and we must hold to the old walls and save. '
        'Both sides listen to you. Speak.'),
    'talk.topic.st_north_8_a': ('Идти на новую землю', 'Go onto the new land'),
    'talk.topic.st_north_8_b': ('Держаться старых стен', 'Hold to the old walls'),
    'story.north.8.a': ('идти на землю, которую отдал лёд', 'to go onto the land the ice gave back'),
    'story.north.8.b': ('держаться старых стен', 'to hold to the old walls'),
    'story.north.8.a_text': (
        'На новую землю. Первые обозы ушли на рассвете, и за ними увязалась половина молодых. Старые ярлы ворчат, но твоё имя уже дали первому двору.',
        'Onto the new land. The first wagons left at dawn and half the young folk followed. The old jarls grumble, but the first farm already bears your name.'),
    'story.north.8.b_text': (
        'Осторожность. Ярлы постарше довольны и благодарят как умеют, серебром. Молодые смотрят на тебя косо: им ты закрыл дорогу.',
        'Caution. The elder jarls are pleased and thank you the way they know, in silver. The young look at you askance: you closed the road for them.'),
    'story.north.9.title': ('Очажный камень', 'The hearthstone'),
    'story.north.9.intro': (
        'В старой столице был общий очаг: от него брал огонь каждый новый двор севера. Камень того очага вывезли перед Расколом и спрятали в подвалах %2$s. '
        'Сходи туда и найди его. Без него любой новый зал будет просто домом.',
        'The old capital had a common hearth: every new farm of the north took its fire from it. The stone of that hearth was carried off before the Sundering and hidden in the cellars of %2$s. '
        'Go there and find it. Without it any new hall is only a house.'),
    'story.north.9.outro': (
        'Нашёл. Он чёрный с одной стороны и до сих пор пахнет дымом. Его повезут сюда на санях, шагом, чтобы не расколоть.',
        'You found it. It is black on one side and still smells of smoke. It will be brought here by sledge, at a walk, so as not to crack it.'),
    'story.north.10.title': ('Конец зимы', 'The end of winter'),
    'story.north.10.intro': (
        'Камень стоит в зале %3$s. Осталось зажечь на нём огонь, и по обычаю это делает тот, кто его принёс. Зажжёшь при всех, и огонь станет общим: его понесут во все дворы севера, а тебя назовут хранителем очага. '
        'Или возьми плату за труд и иди своей дорогой: огонь зажжём сами, и он будет только нашим.',
        'The stone stands in the hall of the %3$s. What remains is to light a fire on it, and by custom this is done by the one who brought it. Light it before everyone and the fire becomes common: it will be carried to every farm of the north, and you will be named keeper of the hearth. '
        'Or take pay for your work and go your own way: we shall light the fire ourselves, and it will be ours alone.'),
    'talk.topic.st_north_10_a': ('Зажечь общий очаг', 'Light the common hearth'),
    'talk.topic.st_north_10_b': ('Взять плату и уйти', 'Take the pay and leave'),
    'story.north.10.a': ('зажечь общий очаг севера', 'to light the common hearth of the north'),
    'story.north.10.b': ('взять плату за очажный камень', 'to take pay for the hearthstone'),
    'story.north.10.a_text': (
        'Огонь занялся с первой искры. К ночи его разнесли по дворам в горшках, и впервые за три поколения во всех окнах севера горит один и тот же огонь. Зима кончилась. Не потому, что растаял лёд, а потому, что люди перестали её ждать.',
        'The fire caught from the first spark. By night it was carried to the farms in pots, and for the first time in three generations the same fire burns in every window of the north. The winter is over. Not because the ice melted, but because people stopped waiting for it.'),
    'story.north.10.b_text': (
        'Плата честная, держи. Огонь мы зажгли сами, и он греет. Но в других дворах о нём узнают от чужих людей. Зима кончилась и так, только без тебя в сагах.',
        'The pay is fair, take it. We lit the fire ourselves and it warms. But other farms will hear of it from strangers. The winter ended anyway, only without you in the sagas.'),
    'story.north.end': ('Конец зимы', 'The End of Winter'),

    # Срединные земли: три ветви
    'story.midland.6.title': ('Мечи на плуги', 'Swords into ploughs'),
    'story.midland.6.intro': (
        'Война наследников кончилась на пергаменте, но не в кузницах. У нас на каждого пахаря по два копья и ни одного целого лемеха. '
        'Принеси в %1$s железа в слитках. Кузнецы перекуют старое оружие, но его не хватит на все поля.',
        'The war of heirs ended on parchment, but not in the smithies. For every ploughman we have two spears and not one whole ploughshare. '
        'Bring iron ingots to %1$s. The smiths will reforge the old weapons, but there will not be enough for all the fields.'),
    'story.midland.6.outro': (
        'Первый лемех кузнец выковал из клинка своего отца. Сказал, отец бы понял. Пахать начнут на этой неделе.',
        'The smith forged the first ploughshare from his father\'s blade. He said his father would have understood. Ploughing starts this week.'),
    'story.midland.7.title': ('Люди без войны', 'Men without a war'),
    'story.midland.7.intro': (
        'Мир оставил без дела тех, кто умеет только воевать. Наёмники обеих ветвей сбились в одну шайку и стоят лагерем у дороги. '
        'Место в журнале. Разгони их. Кто захочет пахать, того примем, но таких будет мало.',
        'Peace left idle those who know only war. The sellswords of both branches gathered into one band and camp by the road. '
        'The place is in your journal. Scatter them. Whoever wants to plough we shall take in, but there will be few.'),
    'story.midland.7.outro': (
        'Двое пришли к воротам и попросили работы. Остальных дорога больше не увидит. Обозы пошли без охраны, такого не было с дедовских времён.',
        'Two came to the gate and asked for work. The road will not see the rest again. The wagons travel unguarded, which has not happened since our grandfathers\' days.'),
    'story.midland.8.title': ('Съезд', 'The assembly'),
    'story.midland.8.intro': (
        'Пора собрать обе ветви за одним столом. Отнеси приглашение в %2$s, отдай любому из тамошних. '
        'Съезд решит, как править дальше, и тебя на него зовут не гостем.',
        'It is time to seat both branches at one table. Take the invitation to %2$s and hand it to anyone there. '
        'The assembly will decide how to rule from now on, and you are called to it not as a guest.'),
    'story.midland.8.outro': (
        'Съезд сошёлся на одном: так, как было, больше нельзя. Дальше спор. Одни хотят совет ветвей, где корона первая среди равных. Другие хотят одну корону без оговорок, чтобы спорить было не с кем. '
        'Последнее слово оставили тому, кто принёс мир.',
        'The assembly agreed on one thing: it cannot go on as before. Then the quarrel began. Some want a council of branches where the crown is first among equals. Others want one crown without conditions, so that there is nobody to quarrel with. '
        'The last word was left to the one who brought peace.'),
    'talk.topic.st_midland_8_a': ('Совет ветвей', 'A council of branches'),
    'talk.topic.st_midland_8_b': ('Одна корона', 'One crown'),
    'story.midland.8.a': ('править советом ветвей', 'to rule by a council of branches'),
    'story.midland.8.b': ('править одной короной', 'to rule by one crown'),
    'story.midland.8.a_text': (
        'Совет ветвей. Спорить будут долго и о каждом мешке, зато мечи останутся в ножнах. В городах говорят, что ты дал им право голоса.',
        'A council of branches. They will argue long and over every sack, but the swords will stay sheathed. In the towns they say you gave them a voice.'),
    'story.midland.8.b_text': (
        'Одна корона. Корона щедра к тем, кто сказал за неё слово, вот её благодарность. Младшая ветвь смолчала, а молчат у нас долго.',
        'One crown. The crown is generous to those who spoke for it, here is its thanks. The younger branch kept silent, and in this land silence lasts.'),
    'story.midland.9.title': ('Грамота присяги', 'The charter of oath'),
    'story.midland.9.intro': (
        'До войны обе ветви клялись на одной грамоте. Её считали сгоревшей, но писарь нашёл след: грамоту спрятали в подвалах %2$s. '
        'Сходи туда и найди её. На новой бумаге мир держится плохо, на старой держался сто лет.',
        'Before the war both branches swore on one charter. It was thought burned, but a scribe found a trace: the charter was hidden in the cellars of %2$s. '
        'Go there and find it. Peace holds poorly on new paper; on the old it held for a hundred years.'),
    'story.midland.9.outro': (
        'Она цела. Печати обеих ветвей рядом, и воск не треснул. Писарь плакал, когда разворачивал.',
        'It is whole. The seals of both branches lie side by side and the wax has not cracked. The scribe wept as he unrolled it.'),
    'story.midland.10.title': ('Последняя печать', 'The last seal'),
    'story.midland.10.intro': (
        'На грамоте есть место для третьей печати. Его оставили тому, кто однажды помирит ветви, и сто лет оно было пустым. '
        'Поставь свою печать рядом с печатями %3$s, и мир будет стоять на твоём слове. Или продай своё место тому, кто больше даст: желающие уже стоят в сенях.',
        'The charter has room for a third seal. It was left for the one who would someday reconcile the branches, and for a hundred years it stayed empty. '
        'Set your seal beside the seals of the %3$s and the peace will stand on your word. Or sell your place to whoever pays most: those willing already wait in the hall.'),
    'talk.topic.st_midland_10_a': ('Поставить свою печать', 'Set my seal'),
    'talk.topic.st_midland_10_b': ('Продать место на грамоте', 'Sell the place on the charter'),
    'story.midland.10.a': ('скрепить мир своей печатью', 'to seal the peace with your own seal'),
    'story.midland.10.b': ('продать место на грамоте присяги', 'to sell the place on the charter of oath'),
    'story.midland.10.a_text': (
        'Три печати. Колокола бьют во всех городах державы, и в этот раз не набат. Летописец дописал страницу и закрыл книгу о войне наследников. Следующую начнут с твоего имени.',
        'Three seals. The bells ring in every town of the realm, and this time it is not an alarm. The chronicler finished the page and closed the book of the war of heirs. The next one will begin with your name.'),
    'story.midland.10.b_text': (
        'Продано. Третью печать поставил купец, и мир теперь стоит на его кошеле. Держится не хуже. Но в хронике записано, кто нашёл грамоту и кто её продал.',
        'Sold. A merchant set the third seal, and the peace now stands on his purse. It holds no worse. But the chronicle records who found the charter and who sold it.'),
    'story.midland.end': ('Последняя печать', 'The Last Seal'),

    # Пустыня: возвращение воды
    'story.desert.6.title': ('Новые русла', 'New channels'),
    'story.desert.6.intro': (
        'Вода вернулась и не знает, куда течь: старые каналы засыпал песок. Копать умеет каждый, а обложить канал нечем. '
        'Принеси в %1$s песчаника. Без кладки вода уйдёт в песок за одну ночь, как ушла в ночь Раскола.',
        'The water has returned and does not know where to flow: sand buried the old channels. Everyone can dig, but there is nothing to line a channel with. '
        'Bring sandstone to %1$s. Without masonry the water will sink into the sand in a single night, as it did on the night of the Sundering.'),
    'story.desert.6.outro': (
        'Первый канал дошёл до садов. Хранитель мерил его шнуром трижды и трижды не поверил.',
        'The first channel has reached the gardens. The keeper measured it with his cord three times and three times did not believe it.'),
    'story.desert.7.title': ('Кто пришёл на воду', 'Who came to the water'),
    'story.desert.7.intro': (
        'На воду идут не только люди. У нового русла завелась нечисть, и водоносы туда больше не ходят. '
        'Место в журнале. Вычисти его, пока вода там не стала считаться проклятой.',
        'Not only people come to water. Foul things have settled by the new channel, and the water carriers no longer go there. '
        'The place is in your journal. Clear it before the water there is called cursed.'),
    'story.desert.7.outro': (
        'Водоносы вернулись на русло в тот же вечер. Первый кувшин оттуда принесли тебе, по обычаю.',
        'The water carriers returned to the channel that same evening. By custom, the first jar from there was brought to you.'),
    'story.desert.8.title': ('Закон колодцев', 'The law of wells'),
    'story.desert.8.intro': (
        'Пока воды не было, закон был простой: шнур хранителя. Теперь воды много, и каждый тянет канал к себе. Отнеси письмо в %2$s, отдай любому из тамошних: '
        'корона зовёт старейшин писать новый закон. Тебя тоже спросят.',
        'While there was no water the law was simple: the keeper\'s cord. Now there is plenty, and everyone pulls a channel toward himself. Take a letter to %2$s and hand it to anyone there: '
        'the crown calls the elders to write a new law. You will be asked too.'),
    'story.desert.8.outro': (
        'Старейшины сошлись и упёрлись. Одни говорят: вода ничья, как воздух, и закон надо выбить на камне у каждого колодца. Другие: вода дорога, пусть платит тот, кто берёт, и казна будет полна. '
        'Решать тому, кто её вернул.',
        'The elders met and dug in. Some say water belongs to no one, like air, and the law must be carved in stone at every well. Others say water is dear, let the taker pay, and the treasury will be full. '
        'It is for the one who brought it back to decide.'),
    'talk.topic.st_desert_8_a': ('Вода ничья', 'Water belongs to no one'),
    'talk.topic.st_desert_8_b': ('За воду платят', 'Water is paid for'),
    'story.desert.8.a': ('объявить воду общей', 'to declare the water common'),
    'story.desert.8.b': ('брать плату за воду', 'to charge for the water'),
    'story.desert.8.a_text': (
        'Ничья. Каменотёсы уже выбивают закон у колодцев, по одной строке на камень. В дальних поселениях твоё имя снова пишут на кувшинах.',
        'No one\'s. The stonecutters are already carving the law at the wells, one line to a stone. In the far settlements your name is written on the jars again.'),
    'story.desert.8.b_text': (
        'Плата. Казна благодарит тебя первой долей, держи. У колодцев теперь стоят счётчики с весами. Пустыня это запомнит: она всё считает.',
        'A price. The treasury thanks you with the first share, take it. Counters with scales now stand at the wells. The desert will remember: it counts everything.'),
    'story.desert.9.title': ('Карта каналов', 'The map of channels'),
    'story.desert.9.intro': (
        'До Раскола вся долина была расчерчена каналами, и где-то была их карта. Хранитель нашёл запись: карту спрятали в подвалах %2$s. '
        'Сходи туда и найди её. По ней видно, где был исток, из которого пила вся держава.',
        'Before the Sundering the whole valley was lined with channels, and somewhere there was a map of them. The keeper found a record: the map was hidden in the cellars of %2$s. '
        'Go there and find it. It shows where the source was from which the whole realm drank.'),
    'story.desert.9.outro': (
        'Карта на коже, и чернила не выцвели. Исток помечен кругом. Хранитель говорит, что знает это место: там всегда росла одна пальма, и никто не понимал почему.',
        'The map is on hide, and the ink has not faded. The source is marked with a circle. The keeper says he knows the place: a single palm always grew there and nobody understood why.'),
    'story.desert.10.title': ('Счёт закрыт', 'The account is closed'),
    'story.desert.10.intro': (
        'Исток откопали. Вода в нём стоит у самого края и ждёт, куда её пустят. По старому праву исток открывает тот, кто его нашёл. '
        'Открой его всем, и вода пойдёт по карте во все поселения %3$s, а твоё имя выбьют на первом камне. Или поставь у истока свою стражу и бери долю с каждого кувшина. Пустыня не осудит. Она посчитает.',
        'The source has been dug out. Its water stands at the very brim and waits to be let go. By old right the source is opened by the one who found it. '
        'Open it to all and the water will run by the map to every settlement of the %3$s, and your name will be carved on the first stone. Or post your own guard at the source and take a share of every jar. The desert will not judge. It will count.'),
    'talk.topic.st_desert_10_a': ('Открыть исток всем', 'Open the source to all'),
    'talk.topic.st_desert_10_b': ('Взять долю с истока', 'Take a share of the source'),
    'story.desert.10.a': ('открыть исток всем', 'to open the source to all'),
    'story.desert.10.b': ('взять долю с истока', 'to take a share of the source'),
    'story.desert.10.a_text': (
        'Вода пошла по всем каналам разом. Хранитель снял с пояса шнур, смотал и положил на крышку главного колодца: мерить больше нечего. Счёт закрыт.',
        'The water ran down every channel at once. The keeper took the cord from his belt, coiled it and laid it on the lid of the main well: there is nothing left to measure. The account is closed.'),
    'story.desert.10.b_text': (
        'Доля твоя, вот первая. Вода идёт, и люди пьют, хоть и платят. Хранитель шнур не убрал: говорит, теперь будет мерить, сколько ты взял.',
        'The share is yours, here is the first. The water flows and people drink, though they pay. The keeper has not put his cord away: he says he will now measure how much you took.'),
    'story.desert.end': ('Счёт закрыт', 'The Account Is Closed'),

    # общее
    'story.ending.sub': ('Хроника державы %s дописана', 'The chronicle of the %s is complete'),
    'story.ending.news': ('%1$s дописал хронику державы %2$s: %3$s', '%1$s completed the chronicle of the %2$s: %3$s'),
    'story.line.ending': ('%1$s: хроника дописана, "%2$s".', '%1$s: the chronicle is complete, "%2$s".'),
    'adv.north_end.desc': ('Дописать хронику северян', 'Complete the northern chronicle'),
    'adv.midland_end.desc': ('Дописать хронику срединного народа', 'Complete the midland chronicle'),
    'adv.desert_end.desc': ('Дописать хронику народа пустыни', 'Complete the desert chronicle'),

    # сценки: жители подходят и говорят
    'story.scene.say': ('%1$s: %2$s', '%1$s: %2$s'),
    'story.scene.herald.0': ('Это ты ходил по делу державы? Тебя ждут те, кто правит. Не тяни.', 'Was it you who went on the realm\'s business? Those who rule are waiting for you. Do not delay.'),
    'story.scene.herald.1': ('Весть уже дошла до дворца. Иди к правителю, советнику или капитану, там хотят слышать всё от тебя.', 'The news has already reached the palace. Go to the ruler, an advisor or the captain; they want to hear it all from you.'),
    'story.scene.gossip.0.a': ('Слыхал? Глава «%s» в хронике дописана.', 'Have you heard? The chapter "%s" of the chronicle is written.'),
    'story.scene.gossip.0.b': ('Слыхал. И говорят, дописал её вот этот самый человек.', 'I have. And they say this very person wrote it.'),
    'story.scene.gossip.1.a': ('Летописец с утра не выходит: пишет про «%s».', 'The chronicler has not come out since morning: he is writing about "%s".'),
    'story.scene.gossip.1.b': ('Пусть пишет. Хоть раз в хронике будет что-то доброе.', 'Let him write. For once the chronicle will hold something good.'),
    'story.scene.gossip.2.a': ('Я своим детям так и скажу: видел того, при ком случилось «%s».', 'I shall tell my children so: I saw the one in whose time "%s" came to pass.'),
    'story.scene.gossip.2.b': ('Скажи. Только не приври, как в прошлый раз.', 'Do. Only do not embellish it like last time.'),

    # библиотека столицы
    'talk.topic.library': ('Покажи библиотеку столицы', 'Show me the library of the capital'),
    'talk.topic.lib_1': ('Книга о Высокой Короне', 'The book of the High Crown'),
    'talk.topic.lib_2': ('Книга о трёх народах', 'The book of the three peoples'),
    'talk.topic.lib_3': ('Книга о державе', 'The book of the realm'),
    'talk.topic.lib_4': ('Книга о моих делах', 'The book of my deeds'),
    'story.lib.hi': ('Библиотека %1$s открыта тем, кому держава верит. Книги из неё не выносят, но писарь снимет тебе список с любой. Какую?',
                     'The library of %1$s is open to those the realm trusts. Books do not leave it, but a scribe will make you a copy of any. Which one?'),
    'story.lib.given': ('Писарь отдал тебе список. Береги: второй раз он пишет неохотно.', 'The scribe handed you the copy. Take care of it: he writes a second one unwillingly.'),
    'story.lib.have': ('Такой список у тебя уже с собой.', 'You already carry such a copy.'),
    'story.lib.author': ('Писарь %s', 'Scribe of %s'),
    'story.lib.title.1': ('О Высокой Короне', 'Of the High Crown'),
    'story.lib.title.2': ('О трёх народах', 'Of the Three Peoples'),
    'story.lib.title.3': ('О державе', 'Of the Realm'),
    'story.lib.title.4': ('О делах путника', 'Of the Traveller\'s Deeds'),
    'story.lib.1.0': ('Прежде все долины жили под одной Высокой Короной. Король сидел в городе, которого теперь нет на картах, и суд его был один для севера, срединных земель и пустыни.',
                      'Once all the valleys lived under one High Crown. The king sat in a city no longer on any map, and his justice was one for the north, the midlands and the desert.'),
    'story.lib.1.1': ('Потом случился Раскол. Горы сдвинулись, реки ушли из русел, а колодцы пустыни высохли за одну ночь. Почему, не знает никто. Каждый народ рассказывает по-своему.',
                      'Then came the Sundering. The mountains moved, the rivers left their beds, and the desert wells dried in a single night. Nobody knows why. Each people tells it in its own way.'),
    'story.lib.1.2': ('Корону разбили на осколки, чтобы ею не завладел никто. Осколков было три, по одному на народ. Их увезли в три города, и все три города пали.',
                      'The Crown was broken into shards so that nobody could claim it. There were three shards, one for each people. They were taken to three cities, and all three cities fell.'),
    'story.lib.1.3': ('Говорят, тот, кто соберёт три осколка и будет при этом королём, сможет сковать Корону заново. Говорят также, что лучше бы ей оставаться разбитой.',
                      'It is said that whoever gathers the three shards while being a king may forge the Crown anew. It is also said that it had better stay broken.'),
    'story.lib.2.0': ('Северяне живут под ледником. Власть у них у ярлов, а закон решает тинг. Главное в доме очаг: огонь берут от соседа и не дают ему погаснуть.',
                      'The northerners live under the glacier. Power lies with the jarls and law is decided by the Thing. The heart of a house is the hearth: fire is taken from a neighbour and never allowed to die.'),
    'story.lib.2.1': ('Срединный народ пашет и считает мешки. Его короли три поколения делили наследство и чуть не извели друг друга. Здесь верят не гербу, а полному амбару.',
                      'The midland people plough and count sacks. Their kings divided an inheritance for three generations and nearly destroyed each other. Here they trust not a coat of arms but a full barn.'),
    'story.lib.2.2': ('Народ пустыни меряет жизнь водой. Хранитель колодца у них выше воеводы, а слово, данное у воды, не берут назад. Пустыня не судит, она считает.',
                      'The desert people measure life in water. The keeper of the well stands above the war leader, and a word given by the water is not taken back. The desert does not judge, it counts.'),
    'story.lib.3.0': ('Держава: %1$s. Народ: %2$s. Столица: %3$s. Правящий дом: %4$s.', 'Realm: %1$s. People: %2$s. Capital: %3$s. Ruling house: %4$s.'),
    'story.lib.3.1': ('Поселений под рукой державы: %1$s. В казне на день записи: %2$s изумрудов.', 'Settlements under the realm\'s hand: %1$s. In the treasury on the day of writing: %2$s emeralds.'),
    'story.lib.4.none': ('О делах этого путника писарю пока нечего записать.', 'Of this traveller\'s deeds the scribe has nothing to write yet.'),
}
