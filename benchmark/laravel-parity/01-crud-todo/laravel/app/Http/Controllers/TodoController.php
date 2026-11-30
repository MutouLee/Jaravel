<?php

namespace App\Http\Controllers;

use App\Http\Requests\TodoRequest;
use App\Models\Todo;
use Illuminate\Http\Request;

class TodoController extends Controller
{
    public function index(Request $request)
    {
        $filter = $request->query('filter', 'all');

        $query = Todo::query();
        if ($filter === 'active') {
            $query->where('done', false);
        } elseif ($filter === 'done') {
            $query->where('done', true);
        }

        return view('todos.index', [
            'todos' => $query->latest('id')->get(),
            'pending' => Todo::where('done', false)->count(),
            'filter' => $filter,
            'status' => session('status'),
        ]);
    }

    public function store(TodoRequest $request)
    {
        Todo::create($request->validated());

        return redirect('/')->with('status', '已添加');
    }

    public function edit(int $id)
    {
        return view('todos.edit', ['todo' => Todo::findOrFail($id)]);
    }

    public function update(TodoRequest $request, int $id)
    {
        $todo = Todo::findOrFail($id);
        $todo->update($request->validated());

        return redirect('/')->with('status', '已更新');
    }

    public function toggle(int $id)
    {
        $todo = Todo::findOrFail($id);
        $todo->done = ! $todo->done;
        $todo->save();

        return redirect('/')->with('status', $todo->done ? '已完成' : '已恢复');
    }

    public function destroy(int $id)
    {
        Todo::findOrFail($id)->delete();

        return redirect('/')->with('status', '已删除');
    }

    public function apiIndex()
    {
        return Todo::latest('id')->get();
    }

    public function apiShow(int $id)
    {
        return Todo::findOrFail($id);
    }
}
