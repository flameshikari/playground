package io.deepcontrol.mobile;

final class Catalog {
    static String title(int id) {
        switch (id) {
            case 1: return "Просто сон";
            case 3: return "Дрим кит";
            case 10: return "Сон медведя";
            case 11: return "Ловец снов";
            case 12: return "Сон совы";
            case 13: return "Сонная пилюля";
            case 14: return "Волны сна";
            case 15: return "Дневной сон";
            case 16: return "Мир сновидений";
            case 17: return "Управление сновидениями";
            case 18: return "Лестница в сновидение";
            case 19: return "Выход из тела";
            case 20: return "Сон будды";
            case 21: return "Каскадное пробуждение";
            case 22: return "Глубокий сон 1";
            case 23: return "Глубокий сон 2";
            case 24: return "Глубокий сон 3";
            case 25: return "Легкий сон";
            case 26: return "Spiro";
            case 100: return "Ом";
            case 101: return "Крим";
            case 102: return "Аим";
            case 103: return "Шрим";
            case 104: return "Аджна";
            case 105: return "Вишудха";
            case 106: return "Свадхистана";
            case 107: return "Анахата";
            case 108: return "Дзен";
            case 109: return "Цунь";
            case 110: return "Гуань";
            case 111: return "Дин";
            case 112: return "Здесь и сейчас";
            case 113: return "Цветок лотоса";
            case 114: return "Зарядка для ума";
            case 115: return "Тишина внутри";
            default: return "Программа " + id;
        }
    }
}
