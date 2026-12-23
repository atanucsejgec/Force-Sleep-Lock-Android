package com.forcesleep.core

/**
 * What to read in the morning. Easy words only, and no digits, number words, names or apostrophes:
 * speech-to-text writes those in ways that wouldn't match.
 */
object Paragraphs {
    val ALL: List<String> = listOf(
        "Good morning. The night is over and a new day is here. I open my eyes and take a slow, deep breath. My body feels heavy now, but it will feel better soon. I will sit up, put my feet on the floor and drink some water. I am awake, and I am ready to start my day.",
        "Every morning gives me a new chance. Yesterday is gone and I cannot change it. Today is still empty, like a clean page in a book. I can fill it with good work and kind words. The best way to begin is to leave my bed. I will stand up now and write a good page today.",
        "Water is the best drink in the morning. My body did not get any water during the long night. When I drink a full glass, my head becomes clear and my eyes open. It is a small and easy habit. It costs me nothing and it helps me a lot. I will go to the kitchen and drink some water now.",
        "The sun is coming up and the birds are already singing. They do not wait for a better time to begin. They wake up early and start to look for food. I can learn something from these small birds. A good day starts with a simple step. I will get out of bed and open the window.",
        "Sleep is important, and I had my time to rest. Now my body needs light and movement. If I go back to sleep, I will feel more tired later. If I stand up now, the sleepy feeling will go away in a few minutes. I choose to be strong this morning. I will wash my face and wake up fully.",
        "A good habit is like a small plant. It needs a little care every day. If I forget it for many days, it becomes weak. If I care for it each morning, it grows into a strong tree. Waking up on time is my small plant. I will take care of it today and again tomorrow.",
        "I want to learn new things in my life. Learning needs time, and the morning is a quiet time. My phone is silent and nobody is calling me. I can read a few pages or practice my English. Small lessons become great knowledge after a year. I will get up now and learn something new today.",
        "My bed is warm and soft, and it asks me to stay. But my dreams will not come true while I am sleeping. People who reach their goals get up even when it is hard. I can do hard things too. This feeling will pass very soon. I will leave my bed now and move closer to my goal.",
        "Fresh air is good for my body and my mind. In the morning the air is cool and the streets are quiet. A short walk can make me happy for the whole day. I do not need a gym or new shoes. I only need to open the door. I will go outside and enjoy the fresh morning air.",
        "Today I will be kind to the people around me. A warm smile can change the day of a tired person. I will listen before I speak and I will say thank you. Kind words are free, but they have great value. Kindness also makes my own heart light. I will start this day with a smile on my face.",
        "Breakfast gives me power for the day. After a long night my body needs good food. I can eat some fruit, bread or eggs. When I eat well, I can think well and work well. When I wake up late, I have no time to eat. I will get up now and make a good breakfast.",
        "I am reading these words with a loud and clear voice. My English is not perfect, and that is fine. Every person makes mistakes when they learn a language. The only real mistake is to stop trying. Each morning my voice becomes a little better. I will keep reading and speaking until it feels easy.",
        "Time is more valuable than money. I can earn more money, but I can never buy more time. The minutes I lose in bed will not come back. The minutes I use well will help me for many years. This quiet morning is a gift to me. I will use my time with care today.",
        "A clean room makes a calm mind. The easiest job in the morning is to make my bed. It takes only a short time and it looks nice. After that I have already finished some work. A small success leads to a bigger success. I will stand up and make my bed right now.",
        "My mother and father worked hard for me. They got up early on many cold mornings. They were tired, but they did not give up. I want to make them proud of me. I can show my thanks through my work. I will get up on time and do my best today.",
        "A river does not stop when it meets a stone. It moves around the stone and keeps going. I will have some problems today, and that is normal. I can stay calm and look for another way. Slow progress is still good progress. I will keep moving like the river until I reach the end.",
        "Exercise makes my body strong and my mind happy. I do not have to run very far. I can stretch my arms, bend my knees and jump a little. My heart will beat faster and I will feel awake. The hardest part is always the start. I will stand up and move my body now.",
        "Before I look at my phone, I will look at the sky. The news and the messages can wait for a while. The morning belongs to me and not to the screen. I want to think my own thoughts before I read the thoughts of others. I will keep my phone down and begin my day in peace.",
        "I am thankful for this new morning. I have a safe home, food to eat and people who love me. Many people in the world do not have these things. When I remember this, my problems look smaller. A thankful heart is a happy heart. I will begin this day with a thankful mind.",
        "A farmer wakes up before the sun. He knows that the field will not wait for him. He plants the seeds, gives them water and then waits with hope. My work is like his field. What I plant today will grow in the future. I will get up now and plant something good.",
        "Today I will finish the most important work before anything else. When the big work is done, the rest of the day feels light. If I wait until night, I will be tired and worried. My mind is fresh in the morning. This is the best time for hard work. I will get ready and begin my work soon.",
        "It is easy to make a promise at night. It is harder to keep it in the morning. Last night I promised myself that I would wake up on time. Now I have a chance to keep my word. When I keep my promises, I trust myself more. I will keep my promise and get out of bed.",
        "Music can change how I feel in the morning. A happy song makes me want to move. I can sing while I wash my face and brush my teeth. It does not matter if my voice is good or bad. Singing wakes up my body and my heart. I will play a happy song and start my day.",
        "Rain or sunshine, the day goes on. I cannot choose the weather, but I can choose how I feel about it. On a dark morning I can turn on the light and make some hot tea. A good mood comes from inside me. I will stand up and make this a bright day.",
        "Great buildings are made from small bricks. Workers put them down slowly and with care. After many days a tall building stands in the city. My life is built in the same way. Every good morning is another strong brick. I will put down a good brick today and build a better life.",
        "I do not have to be perfect today. I only want to be a little better than yesterday. I can read some more pages, eat better food and waste less time. These changes look small, but together they are powerful. Nobody can do this for me. I will get up and take a small step forward.",
        "A friend asked me how to become successful. I said that the answer is simple but not easy. Wake up on time, work with care and never stop learning. Do this again and again for a long time. Most people stop too early. I will not stop, and I will start again this morning.",
        "The room is quiet and the world is slowly waking up. I can hear the sound of my own voice. Reading aloud makes my mind work and pushes the sleep away. With every word I become more awake. My eyes are open and my back is straight. Now I will stand up and walk out of this room.",
        "Healthy sleep needs a regular time. When I go to bed early, waking up becomes easy. When I look at my phone late at night, the morning becomes painful. My body likes the same time every day. I am teaching it a good rhythm. I will get up now and sleep early again tonight.",
        "This alarm is my friend and not my enemy. It does not want to hurt me. It wants to help me live a better life. I set it last night because I know what I want. Now it has done its job and I must do mine. I will thank my alarm and leave my bed with a smile.",
    )

    /** The paragraph after [last], so none comes back before all the others were used. */
    fun next(last: Int): Int = (last + 1).mod(ALL.size)

    fun get(i: Int): String = ALL[i.mod(ALL.size)]
}
