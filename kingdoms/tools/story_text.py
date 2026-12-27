# Тексты сюжета cld_kingdoms. Читается из make_lang.py, ключ: (русский, английский).
# В текстах: %1$s поселение, где идёт разговор, %2$s цель главы, %3$s держава.
STORY = {
    'story.prologue': (
        'Стой, путник. Ты ведь не из наших, по сапогам видно: такую грязь носят только с ничьей земли. Не бойся, у нас чужих не гонят. Это %1$s, земля державы %3$s. '
        'Послушай, раз уж пришёл. Когда-то все эти долины жили под одной Высокой Короной. Потом случился Раскол: горы сдвинулись, реки ушли из русел, а саму Корону разбили на осколки, чтобы она не досталась никому. '
        'С тех пор держав осталось мало, и каждая держится за свои стены. Осколки пропали вместе с павшими городами. Старики говорят, тот, кто соберёт их, сможет снова назвать себя королём. '
        'Хочешь узнать больше, помоги людям делом, а потом иди к тем, кто правит: к правителю, советникам или капитану стражи. Они расскажут, что болит у этой земли. Журнал открывается клавишей N, там будет хроника твоего пути.',
        'Hold, traveller. You are not one of ours, your boots say so: only free land leaves mud like that. Do not worry, we do not chase strangers away. This is %1$s, land of the %3$s. '
        'Listen, since you came. Once all these valleys lived under one High Crown. Then came the Sundering: the mountains moved, the rivers left their beds, and the Crown itself was broken into shards so that nobody could claim it. '
        'Few realms are left since then, and each holds on to its walls. The shards were lost with the fallen cities. The old folk say that whoever gathers them may call himself king again. '
        'If you want to know more, help people with deeds and then go to those who rule: the ruler, the advisors or the guard captain. They will tell you what ails this land. The journal opens with the N key and keeps a chronicle of your path.'),
    'story.topic': ('Что тревожит державу?', 'What troubles the realm?'),
    'story.wait_rank': (
        'Есть дело поважнее писем и дров, но о нём говорят только с теми, кому верят. Стань для нашей державы хотя бы "%2$s", тогда и вернёмся к этому разговору.',
        'There is a matter greater than letters and firewood, but it is spoken of only with those we trust. Become at least "%2$s" to our realm, and we shall return to this talk.'),
    'story.busy': ('Сначала закончи то, о чём мы условились. %2$s. Потом скажи любому из наших и возвращайся ко мне.',
                   'First finish what we agreed on. %2$s. Then tell any of our people and come back to me.'),
    'story.end': ('Всё, что знала эта держава об осколках, ты уже знаешь. Дальше решают корона, соседи и твоя совесть. Хроника в журнале помнит твой путь.',
                  'You already know all this realm knew of the shards. From here the crown, the neighbours and your conscience decide. The chronicle in your journal remembers your path.'),
    'story.shard_found': ('Среди камней павшего города вы нашли осколок Высокой Короны. Отнесите весть тем, кто вас послал.',
                          'Among the stones of the fallen city you found a shard of the High Crown. Carry the news to those who sent you.'),
    'story.shard_item': ('Осколок Высокой Короны', 'Shard of the High Crown'),
    'story.shard_lore': ('Найден в павшем городе. Народ: %s', 'Found in a fallen city. People: %s'),
    'story.three_shards': ('У вас в руках судьба всех трёх народов: осколки севера, срединных земель и пустыни найдены. Советники говорят, что Корону можно сковать заново. Но это уже другая глава.',
                           'The fate of all three peoples is in your hands: the shards of the north, the midlands and the desert are found. The advisors say the Crown can be forged anew. But that is another chapter.'),
    'story.visit': ('Дойти до павшего города %2$s и осмотреть руины (по поручению из %1$s)', 'Reach the fallen city of %2$s and search the ruins (sent from %1$s)'),
    'story.visit_far': ('Дойти до поселения %2$s и осмотреть старые подвалы (по поручению из %1$s)', 'Reach the settlement of %2$s and search the old cellars (sent from %1$s)'),
    'story.quest': ('Хроника. %s', 'Chronicle. %s'),
    'story.done_task': ('Поручение хроники исполнено. Вернитесь к правителю, советнику или капитану державы %s.', 'The chronicle task is done. Return to the ruler, an advisor or the captain of the %s.'),
    'journal.tab.story': ('Хроника', 'Chronicle'),
    'journal.no_story': ('Хроника пуста. Войдите в любое поселение королевства: первый встречный расскажет, с чего всё началось.',
                         'The chronicle is empty. Enter any settlement of a kingdom: the first person you meet will tell how it all began.'),
    'story.line.prologue': ('Пролог. У ворот вам рассказали о Высокой Короне и Расколе.', 'Prologue. At the gate you heard of the High Crown and the Sundering.'),
    'story.line.next': ('%1$s: дальше "%2$s". Идите к правителю, советнику или капитану.', '%1$s: next is "%2$s". Go to the ruler, an advisor or the captain.'),
    'story.line.next_rank': ('%1$s: глава "%2$s" откроется с рангом "%3$s".', '%1$s: the chapter "%2$s" opens at the rank "%3$s".'),
    'story.line.task': ('%1$s: глава "%2$s", поручение взято.', '%1$s: chapter "%2$s", the task is taken.'),
    'story.line.back': ('%1$s: глава "%2$s", вас ждут с ответом.', '%1$s: chapter "%2$s", they await your answer.'),
    'story.line.done': ('%1$s: пройдено "%2$s".', '%1$s: "%2$s" is done.'),
    'story.line.choice.a': ('%1$s: в главе "%2$s" вы выбрали: %3$s.', '%1$s: in "%2$s" you chose: %3$s.'),
    'story.line.shards': ('Осколков Высокой Короны найдено: %s из 3.', 'Shards of the High Crown found: %s of 3.'),
    'adv.root.title': ('Хроника королевств', 'Chronicle of the Kingdoms'),
    'adv.root.desc': ('История Высокой Короны и трёх народов', 'The story of the High Crown and the three peoples'),
    'adv.shards.title': ('Три осколка', 'Three shards'),
    'adv.shards.desc': ('Найти осколки Короны всех трёх народов', 'Find the Crown shards of all three peoples'),
    'adv.north.desc': ('Глава хроники северян', 'A chapter of the northern chronicle'),
    'adv.midland.desc': ('Глава хроники срединного народа', 'A chapter of the midland chronicle'),
    'adv.desert.desc': ('Глава хроники народа пустыни', 'A chapter of the desert chronicle'),
    'adv.prologue.title': ('У ворот', 'At the gate'),
    'adv.prologue.desc': ('Выслушать первого встречного в королевстве', 'Hear out the first person you meet in a kingdom'),

    # Север: Долгая зима
    'story.north.1.title': ('Долгая зима', 'The long winter'),
    'story.north.1.intro': (
        'Ты спрашиваешь, что тревожит державу %3$s. Зима. Не та, что приходит и уходит, а та, что пришла с Расколом и осталась. Ледник над нами живой: каждый год он на ладонь ближе к стенам. '
        'Пока горят общие очаги, люди держатся. Но угольщики не успевают, а лес рядом мы уже свели. Принеси в %1$s угля, сколько унесёшь. Это не подвиг, но с этого у нас начинается всякое доверие.',
        'You ask what troubles the %3$s. Winter. Not the kind that comes and goes, but the one that came with the Sundering and stayed. The glacier above us is alive: each year it is a palm closer to the walls. '
        'While the common hearths burn, people hold. But the charcoal burners cannot keep up, and we have already cut the forest nearby. Bring coal to %1$s, as much as you can carry. It is no great deed, but with us all trust begins there.'),
    'story.north.1.outro': (
        'Очаги будут гореть до оттепели. Знаешь, что говорят у огня? Что лёд пришёл не сам. Что под ледником лежит старая столица севера, и в ней осколок Короны, который зовёт холод. Сказки. Но сказки у нас переживают королей.',
        'The hearths will burn until the thaw. Do you know what they say by the fire? That the ice did not come by itself. That under the glacier lies the old northern capital, and in it a shard of the Crown that calls the cold. Tales. But our tales outlive kings.'),
    'story.north.2.title': ('Волчий перевал', 'The wolf pass'),
    'story.north.2.intro': (
        'Дорогу через перевал заняла нечисть. Раньше её держал дозор, но дозорных не хватает даже на стены. Без перевала мы отрезаны от своих: ни зерна, ни вестей. '
        'Найди их логово и выжги. Место тебе укажет журнал. Вернёшься живым, значит, с тобой можно говорить о большем.',
        'The road over the pass is held by monsters. A watch used to keep it, but we lack watchmen even for the walls. Without the pass we are cut off from our own: no grain, no news. '
        'Find their lair and burn it out. Your journal will show the place. Come back alive and we can speak of greater things.'),
    'story.north.2.outro': (
        'Перевал снова наш. Дозорные нашли там старый камень с клеймом Высокой Короны: дорога эта когда-то вела в столицу севера, а не в пустоту. Значит, сказки про город подо льдом не совсем сказки.',
        'The pass is ours again. The watchmen found an old stone there with the mark of the High Crown: this road once led to the northern capital, not into nothing. So the tales of a city under the ice are not quite tales.'),
    'story.north.3.title': ('Весть из-за льда', 'Word from beyond the ice'),
    'story.north.3.intro': (
        'Нужно отнести письмо в %2$s. В нём правда, которую мы скрывали: ледник за это лето прошёл втрое больше обычного. Через поколение он будет у наших ворот. '
        'Отнеси и отдай любому из тамошних. А когда вернёшься, скажешь мне, как они это приняли.',
        'A letter must go to %2$s. It holds a truth we kept hidden: this summer the glacier moved three times more than usual. In a generation it will be at our gates. '
        'Carry it and hand it to anyone there. And when you return, tell me how they took it.'),
    'story.north.3.outro': (
        'Письмо дошло. Теперь решать тебе, раз уж ты нёс эту весть: объявить людям правду о леднике на площади или оставить её между ярлами. Правда может поднять людей на поиски города подо льдом. А может поднять их в дорогу, прочь отсюда.',
        'The letter arrived. Now you decide, since you carried the word: announce the truth about the glacier in the square, or keep it among the jarls. The truth may rouse people to seek the city under the ice. Or it may send them on the road, away from here.'),
    'talk.topic.st_north_3_a': ('Сказать людям правду', 'Tell the people the truth'),
    'talk.topic.st_north_3_b': ('Оставить между ярлами', 'Keep it among the jarls'),
    'story.north.3.a': ('сказать правду о леднике', 'to tell the truth about the glacier'),
    'story.north.3.b': ('скрыть правду о леднике', 'to hide the truth about the glacier'),
    'story.north.3.a_text': ('Так тому и быть. На площади было тихо, а потом старый кузнец сказал: значит, пойдём и найдём этот город. Тебя здесь запомнят как человека, который не врёт.',
                             'So be it. The square was silent, and then the old smith said: then we go and find that city. You will be remembered here as one who does not lie.'),
    'story.north.3.b_text': ('Разумно. Людям хватает своих страхов. Ярлы благодарят тебя за молчание, вот их серебро в изумрудах. Но помни: теперь это и твоя тайна.',
                             'Sensible. People have fears enough. The jarls thank you for your silence, here is their silver in emeralds. But remember: it is your secret now too.'),
    'story.north.4.title': ('Город подо льдом', 'The city under the ice'),
    'story.north.4.intro': (
        'Мы нашли место. Старые карты и камень с перевала сходятся на одном: %2$s. Там стоял город, который не пережил Раскол. Иди туда и осмотри, что осталось. '
        'Если сказки не врут, осколок северной Короны лежит среди камней. Не бери с собой никого, кому не веришь.',
        'We have found the place. The old maps and the stone from the pass agree on one thing: %2$s. A city stood there that did not live through the Sundering. Go and see what is left. '
        'If the tales do not lie, the shard of the northern Crown lies among the stones. Take no one with you whom you do not trust.'),
    'story.north.4.outro': (
        'Ты держал его в руках. Холодный, верно? Говорят, он остывает, когда рядом нет хозяина. Осталось решить, кто будет его хозяином.',
        'You held it in your hands. Cold, is it not? They say it grows cold when no master is near. It remains to decide who its master shall be.'),
    'story.north.5.title': ('Чей осколок', 'Whose shard'),
    'story.north.5.intro': (
        'Осколок севера найден, и нашёл его ты. По закону находка в павшем городе ничья. По совести она принадлежит тем, кто мёрз здесь три поколения. '
        'Отдай его короне %3$s, и тебя назовут другом севера: с таким словом идут в советники. Или оставь себе. Тогда ты уже не слуга этой державы, а тот, с кем ей придётся считаться.',
        'The shard of the north is found, and you found it. By law a find in a fallen city is no one\'s. By conscience it belongs to those who froze here for three generations. '
        'Give it to the crown of the %3$s and you will be called a friend of the north: with such a word men become advisors. Or keep it. Then you are no longer a servant of this realm but someone it must reckon with.'),
    'talk.topic.st_north_5_a': ('Отдать осколок короне', 'Give the shard to the crown'),
    'talk.topic.st_north_5_b': ('Оставить осколок себе', 'Keep the shard'),
    'story.north.5.a': ('отдать осколок короне севера', 'to give the shard to the northern crown'),
    'story.north.5.b': ('оставить осколок севера себе', 'to keep the northern shard'),
    'story.north.5.a_text': ('Север этого не забудет. Осколок ляжет в тронном зале, и говорят, в тот же день ледник остановился. Может, совпадение. Но людям нужно во что-то верить.',
                             'The north will not forget it. The shard will lie in the throne hall, and they say the glacier stopped that same day. A coincidence, maybe. But people need something to believe in.'),
    'story.north.5.b_text': ('Что ж. Силой отнимать не станем: не для того мы пережили зиму, чтобы драться с тем, кто чистил нам перевал. Но дверь тронного зала для тебя теперь открывается туже.',
                             'Well. We will not take it by force: we did not outlive the winter to fight the one who cleared our pass. But the door of the throne hall opens harder for you now.'),

    # Срединные земли: Война наследников
    'story.midland.1.title': ('Пустые амбары', 'Empty granaries'),
    'story.midland.1.intro': (
        'Что тревожит державу %3$s? Память. Наши деды пережили войну наследников только потому, что амбары были полны. С тех пор у нас считают не золото, а мешки. '
        'В этом году мешков мало: половина полей ушла под новые русла. Принеси в %1$s хлеба. Кто кормит город в тощий год, тому здесь верят больше, чем гербу.',
        'What troubles the %3$s? Memory. Our grandfathers lived through the war of the heirs only because the granaries were full. Since then we count sacks, not gold. '
        'This year the sacks are few: half the fields went under new riverbeds. Bring bread to %1$s. Whoever feeds a town in a lean year is trusted here more than a coat of arms.'),
    'story.midland.1.outro': (
        'Хлеб роздан. Знаешь, из-за чего на самом деле дрались наследники? Не из-за полей. Каждый хотел осколок Короны: с ним любой бастард становился законным королём. Осколок срединных земель так никто и не нашёл.',
        'The bread is given out. Do you know what the heirs truly fought over? Not the fields. Each wanted a shard of the Crown: with it any bastard became a lawful king. The shard of the midlands was never found.'),
    'story.midland.2.title': ('Старая дорога', 'The old road'),
    'story.midland.2.intro': (
        'На старой дороге засела шайка. Говорят, ими командует человек, который называет себя наследником Высокой Короны. Смешно, но обозы он грабит всерьёз. '
        'Разори их стан: место отмечено в журнале. И посмотри, что у них за знамя.',
        'A band has settled on the old road. They say it is led by a man who calls himself heir to the High Crown. Laughable, but he robs the wagons in earnest. '
        'Destroy their camp: the place is marked in your journal. And see what banner they fly.'),
    'story.midland.2.outro': (
        'Знамя ты описал верно: это герб младшей ветви, той, что проиграла войну. Значит, претендент настоящий, хоть и нищий. И сидит он, по слухам, в одном из наших же замков, под чужим именем.',
        'You described the banner rightly: it is the arms of the younger branch, the one that lost the war. So the pretender is real, though a beggar. And rumour has it he sits in one of our own castles under another name.'),
    'story.midland.3.title': ('Письмо претенденту', 'A letter to the pretender'),
    'story.midland.3.intro': (
        'Отнеси письмо в %2$s. В нём корона предлагает претенденту мир: земля и титул в обмен на отказ от прав. Отдай письмо любому из тамошних, оно дойдёт до нужных рук. '
        'А по дороге подумай, на чьей ты стороне. Ответ он передаст через тебя.',
        'Carry a letter to %2$s. In it the crown offers the pretender peace: land and a title in exchange for giving up his claim. Hand the letter to anyone there, it will reach the right hands. '
        'And on the way think about whose side you are on. He will send his answer through you.'),
    'story.midland.3.outro': (
        'Претендент ответил просто: пусть решит тот, кто принёс письмо. Он устал воевать, но и кланяться не хочет. Скажешь слово за корону, он примет мир. Скажешь за него, у короны появится соперник с твоим голосом за спиной.',
        'The pretender answered simply: let the one who carried the letter decide. He is tired of war but will not bow either. Speak for the crown and he accepts peace. Speak for him and the crown gains a rival with your voice behind him.'),
    'talk.topic.st_midland_3_a': ('Слово за корону и мир', 'Speak for the crown and peace'),
    'talk.topic.st_midland_3_b': ('Слово за претендента', 'Speak for the pretender'),
    'story.midland.3.a': ('поддержать корону', 'to support the crown'),
    'story.midland.3.b': ('поддержать претендента', 'to support the pretender'),
    'story.midland.3.a_text': ('Мир подписан. Претендент получил замок и титул, а держава впервые за три поколения спит без оглядки на свои же стены. Это твоих рук дело.',
                               'The peace is signed. The pretender got a castle and a title, and for the first time in three generations the realm sleeps without watching its own walls. That is your doing.'),
    'story.midland.3.b_text': ('Вот как. Что ж, у младшей ветви появился друг. Корона тебя не тронет: слишком многим ты здесь помог. Но за столом совета о тебе теперь говорят вполголоса. Претендент прислал кошель: на дорогу.',
                               'So that is how it is. Well, the younger branch has a friend now. The crown will not touch you: you have helped too many here. But at the council table they speak of you in low voices now. The pretender sent a purse: for the road.'),
    'story.midland.4.title': ('Поле последней битвы', 'The field of the last battle'),
    'story.midland.4.intro': (
        'Война наследников кончилась у стен города, которого больше нет: %2$s. Говорят, последний из старших наследников погиб там с осколком Короны на груди, и никто не посмел его снять. '
        'Сходи туда. Если осколок существует, он там, под камнями.',
        'The war of the heirs ended at the walls of a city that is no more: %2$s. They say the last of the elder heirs died there with a shard of the Crown on his chest, and nobody dared take it off. '
        'Go there. If the shard exists, it is there, under the stones.'),
    'story.midland.4.outro': (
        'Значит, правда. Из-за этого куска металла наши деды вырезали друг друга. Теперь он у тебя, и обе ветви смотрят на твои руки.',
        'So it is true. For this piece of metal our grandfathers slaughtered each other. Now you have it, and both branches are watching your hands.'),
    'story.midland.5.title': ('Конец войны', 'The end of the war'),
    'story.midland.5.intro': (
        'С осколком срединных земель любой спор о праве решается за день. Отдай его короне %3$s, и война наследников кончится по-настоящему, а тебе найдётся место у трона. '
        'Или оставь себе. Тогда наследников станет трое: корона, претендент и ты.',
        'With the midland shard any dispute of right is settled in a day. Give it to the crown of the %3$s and the war of the heirs truly ends, and a place by the throne will be found for you. '
        'Or keep it. Then there will be three heirs: the crown, the pretender and you.'),
    'talk.topic.st_midland_5_a': ('Отдать осколок короне', 'Give the shard to the crown'),
    'talk.topic.st_midland_5_b': ('Оставить осколок себе', 'Keep the shard'),
    'story.midland.5.a': ('отдать осколок короне срединных земель', 'to give the shard to the midland crown'),
    'story.midland.5.b': ('оставить осколок срединных земель себе', 'to keep the midland shard'),
    'story.midland.5.a_text': ('Вот теперь война кончилась. Летописец уже точит перо: твоё имя будет в хронике рядом с именами королей.',
                               'Now the war is over. The chronicler is already sharpening his quill: your name will stand in the chronicle beside the names of kings.'),
    'story.midland.5.b_text': ('Третий наследник. Что ж, такого у нас ещё не было. Корона не станет ссориться с тобой сегодня. Но запомни: в этой земле за такие вещи рано или поздно приходят.',
                               'A third heir. Well, we have not had that before. The crown will not quarrel with you today. But remember: in this land, sooner or later, someone comes for such things.'),

    # Пустыня: Ушедшая вода
    'story.desert.1.title': ('Счёт воды', 'The count of water'),
    'story.desert.1.intro': (
        'Что тревожит державу %3$s? То же, что и всегда: вода. Наш колодец последний из сотни. Каждое утро хранитель меряет уровень шнуром, и каждое утро шнур нужен длиннее. '
        'Принеси в %1$s воды в вёдрах. Это капля, но у нас по каплям судят о людях.',
        'What troubles the %3$s? The same as always: water. Our well is the last of a hundred. Every morning the keeper measures the level with a cord, and every morning the cord must be longer. '
        'Bring water in buckets to %1$s. It is a drop, but here people are judged by drops.'),
    'story.desert.1.outro': (
        'Вода в цистерне. Хранитель просил передать: в ночь Раскола колодцы не просто высохли. Вода ушла вся разом, в одну сторону, будто её позвали. Старые говорят, её позвал осколок Короны, упавший в провал.',
        'The water is in the cistern. The keeper asked me to tell you: on the night of the Sundering the wells did not simply dry up. The water left all at once, in one direction, as if it had been called. The old ones say it was called by a shard of the Crown that fell into a sinkhole.'),
    'story.desert.2.title': ('Сухой колодец', 'The dry well'),
    'story.desert.2.intro': (
        'У старого сухого колодца завелась нечисть. Караванщики обходят его за полдня пути, а это наша единственная дорога к соседям. '
        'Вычисти это место, оно отмечено в журнале. И загляни в сам колодец: хранитель хочет знать, сухо ли там до сих пор.',
        'Monsters have settled by the old dry well. The caravan men go half a day around it, and it is our only road to the neighbours. '
        'Clear the place, it is marked in your journal. And look into the well itself: the keeper wants to know if it is still dry.'),
    'story.desert.2.outro': (
        'На дне сыро, говоришь? Хранитель чуть не выронил шнур. Вода возвращается к старым колодцам. Значит, то, что её держало, сдвинулось с места. Или кто-то его сдвинул.',
        'Damp at the bottom, you say? The keeper nearly dropped his cord. Water is coming back to the old wells. So whatever held it has moved. Or someone moved it.'),
    'story.desert.3.title': ('Делёж воды', 'Sharing the water'),
    'story.desert.3.intro': (
        'Отнеси письмо в %2$s. Там тоже видели сырость в сухих колодцах и теперь требуют пересчитать доли воды: им больше, столице меньше. Корона предлагает подождать. '
        'Отдай письмо любому из тамошних и возвращайся с тем, что услышишь.',
        'Carry a letter to %2$s. They too have seen damp in the dry wells and now demand a new count of the water shares: more for them, less for the capital. The crown proposes to wait. '
        'Hand the letter to anyone there and come back with what you hear.'),
    'story.desert.3.outro': (
        'Они ждать не хотят. И те и другие по-своему правы, а ты единственный, кого слушают обе стороны: ты носил воду одним и чистил дорогу другим. Скажи, как делить: поровну между поселениями или по старшинству, столице первой.',
        'They will not wait. Both are right in their own way, and you are the only one both sides listen to: you carried water for some and cleared the road for others. Say how to share it: equally among the settlements or by seniority, the capital first.'),
    'talk.topic.st_desert_3_a': ('Делить воду поровну', 'Share the water equally'),
    'talk.topic.st_desert_3_b': ('Столице первой', 'The capital first'),
    'story.desert.3.a': ('делить воду поровну', 'to share the water equally'),
    'story.desert.3.b': ('дать воду столице первой', 'to give the capital water first'),
    'story.desert.3.a_text': ('Поровну. Столица ворчит, но шнур хранителя теперь один на всех. В дальних поселениях твоё имя пишут на кувшинах, а это у нас выше любого титула.',
                              'Equally. The capital grumbles, but the keeper\'s cord is now one for all. In the far settlements they write your name on the jars, and with us that is above any title.'),
    'story.desert.3.b_text': ('Столице первой. Корона благодарна и щедра, вот её благодарность. В дальних поселениях про тебя теперь говорят иначе, но караваны туда всё равно пойдут через столицу.',
                              'The capital first. The crown is grateful and generous, here is its thanks. In the far settlements they speak of you differently now, but the caravans will go there through the capital anyway.'),
    'story.desert.4.title': ('Провал', 'The sinkhole'),
    'story.desert.4.intro': (
        'Хранитель проследил, откуда возвращается вода. Все нити сходятся к одному месту: %2$s. Там был город, который в ночь Раскола ушёл в провал вместе с колодцами. '
        'Иди туда и ищи среди стен. Если осколок пустынной Короны существует, он там.',
        'The keeper traced where the water returns from. All threads lead to one place: %2$s. There was a city that fell into a sinkhole with its wells on the night of the Sundering. '
        'Go there and search among the walls. If the shard of the desert Crown exists, it is there.'),
    'story.desert.4.outro': (
        'Тёплый, как нагретый камень. Хранитель говорит, пока осколок лежал в провале, он тянул воду к себе. Теперь он тянет её туда, где он сам.',
        'Warm as a sun-heated stone. The keeper says that while the shard lay in the sinkhole it drew the water to itself. Now it draws it to wherever it is.'),
    'story.desert.5.title': ('Куда течёт вода', 'Where the water flows'),
    'story.desert.5.intro': (
        'Ты понимаешь, что держишь. Где осколок, там и вода. Отдай его короне %3$s, и колодцы столицы наполнятся, а тебя назовут тем, кто вернул воду. '
        'Или оставь себе. Тогда вода пойдёт за тобой: в твою колонию, на твою землю. Никто тебя не осудит вслух. Пустыня не осуждает, она считает.',
        'You understand what you hold. Where the shard is, there is water. Give it to the crown of the %3$s and the capital\'s wells will fill, and you will be named the one who brought the water back. '
        'Or keep it. Then the water will follow you: to your colony, to your land. Nobody will judge you aloud. The desert does not judge, it counts.'),
    'talk.topic.st_desert_5_a': ('Отдать осколок короне', 'Give the shard to the crown'),
    'talk.topic.st_desert_5_b': ('Оставить осколок себе', 'Keep the shard'),
    'story.desert.5.a': ('отдать осколок короне пустыни', 'to give the shard to the desert crown'),
    'story.desert.5.b': ('оставить осколок пустыни себе', 'to keep the desert shard'),
    'story.desert.5.a_text': ('На рассвете хранитель вытянул шнур сухим только наполовину. Впервые на его веку. Твоё имя выбьют на крышке главного колодца.',
                              'At dawn the keeper drew his cord up only half dry. For the first time in his life. Your name will be carved on the lid of the main well.'),
    'story.desert.5.b_text': ('Вода пойдёт за тобой. Корона запомнит это без злобы, но запомнит. У нас говорят: кто унёс воду, тот однажды вернётся за остальным.',
                              'The water will follow you. The crown will remember it without malice, but it will remember. We have a saying: whoever carried off the water will one day come back for the rest.'),
}
