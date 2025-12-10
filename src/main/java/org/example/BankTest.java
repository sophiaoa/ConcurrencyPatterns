package org.example;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;

// Клас Рахунок
class Account {
    private final int id;
    private int balance;
    // Кожен рахунок має свій власний "замок"
    private final Lock lock = new ReentrantLock();

    public Account(int id, int initialBalance) {
        this.id = id;
        this.balance = initialBalance;
    }

    public int getId() { return id; }

    // Методи для зняття та поповнення (не синхронізовані, бо ми будемо блокувати ззовні)
    public void withdraw(int amount) { balance -= amount; }
    public void deposit(int amount) { balance += amount; }
    public int getBalance() { return balance; }
    public Lock getLock() { return lock; }
}

// Клас Банк з безпечним методом переказу
class Bank {
    public void transfer(Account from, Account to, int amount) {
        // Уникаємо переказу самому собі
        if (from.getId() == to.getId()) return;

        // --- УНИКНЕННЯ DEADLOCK ---
        // Блокуємо рахунки в певному порядку, спочатку той, у якого менший ID.
        Account firstLock = from.getId() < to.getId() ? from : to;
        Account secondLock = from.getId() < to.getId() ? to : from;

        firstLock.getLock().lock(); // Закриваємо перший рахунок
        try {
            secondLock.getLock().lock(); // Закриваємо другий рахунок
            try {
                // Перевіряємо, чи достатньо грошей
                if (from.getBalance() >= amount) {
                    from.withdraw(amount);
                    to.deposit(amount);
                }
            } finally {
                secondLock.getLock().unlock(); // Відкриваємо другий
            }
        } finally {
            firstLock.getLock().unlock(); // Відкриваємо перший
        }
    }
}

public class BankTest {
    static void main(String[] args) throws InterruptedException {
        Bank bank = new Bank();
        List<Account> accounts = new ArrayList<>();
        int numberOfAccounts = 100; // Створюємо 100 рахунків

        Random random = new Random();

        // Кладемо на рахунки випадкову кількість грошей
        for (int i = 0; i < numberOfAccounts; i++) {
            int initialBalance = 1000 + random.nextInt(1000);
            accounts.add(new Account(i, initialBalance));
        }

        // Підрахунок грошей ДО тестів
        int totalStart = sumAll(accounts);
        System.out.println("Загальна сума на початку: " + totalStart);

        // --- ВИКОРИСТАННЯ ПУЛУ ПОТОКІВ (Thread Pool) ---
        // Замість ручного створення тисяч потоків, ми доручаємо це сервісу
        ExecutorService service = Executors.newCachedThreadPool();

        // Запускаємо 10 000 транзакцій
        for (int i = 0; i < 10000; i++) {
            service.submit(() -> {
                Account from = accounts.get(random.nextInt(numberOfAccounts));
                Account to = accounts.get(random.nextInt(numberOfAccounts));
                int amount = random.nextInt(100); // Випадкова сума до 100
                bank.transfer(from, to, amount);
            });
        }

        // Чекаємо завершення всіх потоків
        service.shutdown();
        service.awaitTermination(1, TimeUnit.MINUTES);

        // Підрахунок грошей ПІСЛЯ тестів
        int totalEnd = sumAll(accounts);
        System.out.println("Загальна сума в кінці: " + totalEnd);

        if (totalStart == totalEnd) {
            System.out.println("Успіх! Гроші ніде не зникли і deadlock не виник.");
        } else {
            System.out.println("Помилка! Суми не сходяться.");
        }
    }

    // Допоміжний метод для підрахунку всіх грошей
    private static int sumAll(List<Account> accounts) {
        int sum = 0;
        for (Account a : accounts) {
            // Тут теж треба блокувати, щоб ніхто не змінив баланс під час підрахунку
            a.getLock().lock();
            try {
                sum += a.getBalance();
            } finally {
                a.getLock().unlock();
            }
        }
        return sum;
    }
}