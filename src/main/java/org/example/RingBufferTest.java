package org.example;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;

// Клас Кільцевого Буфера
class CircularBuffer {
    private final String[] buffer;
    private final int capacity;

    // Індекси для читання (head) та запису (tail)
    private int head = 0;
    private int tail = 0;

    // Інструменти для блокування та очікування
    private final Lock lock = new ReentrantLock();
    // Умова "Не пустий": чекаємо тут, якщо хочемо взяти, а буфер пустий
    private final Condition notEmpty = lock.newCondition();
    // Умова "Не повний": чекаємо тут, якщо хочемо покласти, а місця немає
    private final Condition notFull = lock.newCondition();

    public CircularBuffer(int size) {
        // Розмір масиву робимо на 1 більше, щоб розрізняти "повний" і "пустий" стани
        this.capacity = size + 1;
        this.buffer = new String[this.capacity];
    }

    // Метод: Покласти повідомлення в буфер
    public void put(String message) throws InterruptedException {
        lock.lock(); // Закриваємо доступ іншим
        try {
            // Поки буфер повний — чекаємо
            while (isFull()) {
                notFull.await();
            }

            // Кладемо дані
            buffer[tail] = message;
            // Зсуваємо хвіст вперед (по колу)
            tail = (tail + 1) % capacity;

            // Подаємо сигнал тим, хто чекає на читання
            notEmpty.signal();
        } finally {
            lock.unlock(); // Відкриваємо доступ
        }
    }

    // Метод: Взяти повідомлення з буфера
    public String take() throws InterruptedException {
        lock.lock();
        try {
            // Поки буфер пустий — чекаємо
            while (isEmpty()) {
                notEmpty.await();
            }

            // Беремо дані
            String message = buffer[head];
            // Зсуваємо вперед (по колу)
            head = (head + 1) % capacity;

            // Подаємо сигнал тим, хто чекає на запис
            notFull.signal();

            return message;
        } finally {
            lock.unlock();
        }
    }

    // Логіка перевірки
    private boolean isEmpty() {
        return head == tail;
    }

    private boolean isFull() {
        return (tail + 1) % capacity == head;
    }
}

public class RingBufferTest {
    public static void main(String[] args) throws InterruptedException {
        // Створюємо два буфери
        CircularBuffer buffer1 = new CircularBuffer(10);
        CircularBuffer buffer2 = new CircularBuffer(10);

        // ЕТАП 1: 5 потоків-генераторів (Producers)
        for (int i = 1; i <= 5; i++) {
            final int threadNum = i;
            Thread producer = new Thread(() -> {
                try {
                    while (true) {
                        String msg = "Потік №" + threadNum + " згенерував повідомлення";
                        buffer1.put(msg);
                        // Маленька пауза, щоб не заспамити миттєво
                        Thread.sleep(100);
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
            producer.setDaemon(true); // Робимо демоном (фоновим)
            producer.start();
        }

        // ЕТАП 2: 2 потоки-перекладачі (Middlemen)
        for (int i = 1; i <= 2; i++) {
            final int threadNum = i;
            Thread translator = new Thread(() -> {
                try {
                    while (true) {
                        // Беремо з першого буфера
                        String msgFromFirst = buffer1.take();

                        // "Перекладаємо" (створюємо нове повідомлення)
                        String newMsg = "Потік №" + threadNum + " переклав повідомлення [" + msgFromFirst + "]";

                        // Кладемо в другий буфер
                        buffer2.put(newMsg);
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
            translator.setDaemon(true); // Робимо демоном
            translator.start();
        }

        // ЕТАП 3: Основний потік читає 100 повідомлень
        System.out.println("Починаємо читання повідомлень...");
        for (int i = 1; i <= 100; i++) {
            String finalMessage = buffer2.take();
            System.out.println("Отримано (" + i + "/100): " + finalMessage);
        }

        System.out.println("Роботу завершено! Всі фонові потоки зупиняться автоматично.");
    }
}
